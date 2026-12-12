/* MicroJava Parser
   ================
   Recursive descent parser: one method per grammar rule.
   Step A: infrastructure, declarations, method headers, blocks.
   Step B: expressions, designators and simple statements.
   Step C: if / while statements and conditions.
   Step D: declarations are entered into the symbol table (Tab).
   Step E: names are resolved and types are checked in statements and expressions.
   Step F: code generation for declarations, expressions, assignments and I/O.
   Step G: method calls, parameters, return values and the standard methods.
   Step H: jumps: if, while, break and conditions with && and || (short-circuit).
----------------------------------------------------------------------*/

package MJ;

public class Parser {
	public static int errors;          // number of syntax and semantic errors

	private static Token t;            // last recognized token
	private static Token la;           // lookahead token (not yet recognized)
	private static int   sym;          // kind of the lookahead token

	private static Obj curMeth;        // method whose body is being parsed
	private static int loopDepth;      // number of enclosing while loops
	private static int tempBase;       // first temporary local variable of the current method
	private static boolean usesTemps;  // does the current method need the two temporaries?

	private static Label breakLabel;   // exit of the innermost loop (target of break)

	// Texts used in error messages, indexed by token kind.
	private static final String[] tokenText = {
		"invalid token", "identifier", "number", "character constant",
		"'+'", "'-'", "'*'", "'/'", "'%'",
		"'=='", "'!='", "'<'", "'<='", "'>'", "'>='", "'&&'", "'||'", "'='", "'++'", "'--'",
		"';'", "','", "'.'", "'('", "')'", "'['", "']'", "'{'", "'}'",
		"'break'", "'class'", "'else'", "'final'", "'if'", "'new'", "'print'", "'program'",
		"'read'", "'return'", "'void'", "'while'", "end of file"
	};

	// Thrown by syntaxError() to stop parsing at the first syntax error.
	private static class Abort extends RuntimeException {}

	// ---------- helper methods ----------

	// Moves one token forward: la becomes t, and a new la is read.
	private static void scan() {
		t   = la;
		la  = Scanner.next();
		sym = la.kind;
	}

	// Recognizes the expected token kind or reports a syntax error.
	private static void check(int expected) {
		if (sym == expected) scan();
		else syntaxError(tokenText[expected] + " expected");
	}

	// Prints an error message at the position of the lookahead token and counts it.
	public static void error(String msg) {
		System.out.println(la == null ? "-- " + msg : "-- line " + la.line + ", col " + la.col + ": " + msg);
		errors++;
	}

	// Prints a semantic error at the position of the last recognized token
	// (usually the name that has just been read) and counts it. Parsing goes on.
	public static void semError(String msg) {
		System.out.println(t == null ? "-- " + msg : "-- line " + t.line + ", col " + t.col + ": " + msg);
		errors++;
	}

	// Reports a too-large number of declared variables once.
	private static void checkVarLimit(int max, String what) {
		if (Tab.curScope.nVars == max + 1) semError("too many " + what);
	}

	// Reports a syntax error and stops parsing.
	private static void syntaxError(String msg) {
		error(msg);
		throw new Abort();
	}

	// True if a token of kind s can start an expression (the FIRST set of Expr).
	private static boolean startsExpr(int s) {
		return s == Token.minus || s == Token.ident || s == Token.number
		    || s == Token.charCon || s == Token.new_ || s == Token.lpar;
	}

	// True if the operand denotes something that can be assigned to.
	private static boolean isVar(Operand x) {
		return x.kind == Operand.Local || x.kind == Operand.Static
		    || x.kind == Operand.Fld   || x.kind == Operand.Elem;
	}

	// Type checks. noType is the type of erroneous operands; it matches everything,
	// so that one mistake does not cause a chain of follow-up errors.
	private static boolean isInt(Struct s) {
		return s == Tab.intType || s == Tab.noType;
	}

	private static boolean isIntOrChar(Struct s) {
		return s == Tab.intType || s == Tab.charType || s == Tab.noType;
	}

	// True for an operand that is the result of an earlier error (its type is unknown).
	// A void method also has type noType, but its kind is Meth.
	private static boolean erroneous(Operand x) {
		return x.type == Tab.noType && x.kind != Operand.Meth;
	}

	private static boolean assignable(Struct src, Struct dst) {
		return src == Tab.noType || dst == Tab.noType || src.assignableTo(dst);
	}

	private static boolean compatible(Struct a, Struct b) {
		return a == Tab.noType || b == Tab.noType || a.compatibleWith(b);
	}

	// Generates the instruction for a call of method m (the arguments are already on the stack).
	// ord and chr need no code (a char is an int on the stack); len needs arraylength.
	private static void emitCall(Operand m) {
		if (m.kind != Operand.Meth) return;
		Obj o = m.obj;
		if (o == Tab.ordObj || o == Tab.chrObj) {
			// nothing to do
		} else if (o == Tab.lenObj) {
			Code.put(Code.arraylength);
		} else {
			Code.put(Code.call);
			Code.put2(o.adr);
		}
	}

	// ---------- grammar rules ----------

	// Program = "program" ident {ConstDecl | VarDecl | ClassDecl} "{" {MethodDecl} "}".
	private static void program() {
		check(Token.program_);
		check(Token.ident);
		Obj prog = Tab.insert(Obj.Prog, t.val, Tab.noType);
		Tab.openScope();                                   // global scope
		while (sym != Token.lbrace && sym != Token.eof) {
			switch (sym) {
				case Token.final_: constDecl(); break;
				case Token.ident:  varDecl(32768, "global variables"); break;
				case Token.class_: classDecl(); break;
				default: syntaxError("declaration or '{' expected");
			}
		}
		check(Token.lbrace);
		while (sym == Token.ident || sym == Token.void_) methodDecl();
		check(Token.rbrace);
		prog.locals = Tab.curScope.locals;                 // the global scope stays open
		Code.dataSize = Tab.curScope.nVars;                // size of the global data area
	}

	// The program must contain "void main()" without parameters.
	private static void checkMain() {
		Obj main = null;
		for (Obj p = Tab.curScope.locals; p != null; p = p.next)
			if (p.name.equals("main")) main = p;
		if (main == null || main.kind != Obj.Meth) {
			error("method main not found");
		} else {
			if (main.type != Tab.noType) error("method main must be declared as void");
			if (main.nPars != 0)         error("method main must not have parameters");
		}
	}

	// ConstDecl = "final" Type ident "=" (number | charCon) ";".
	private static void constDecl() {
		check(Token.final_);
		Struct type = type();
		check(Token.ident);
		Obj con = Tab.insert(Obj.Con, t.val, type);
		check(Token.assign);
		if (sym == Token.number) {
			scan();
			if (type != Tab.intType && type != Tab.noType) semError("int constant needs type int");
			con.val = t.numVal;
		} else if (sym == Token.charCon) {
			scan();
			if (type != Tab.charType && type != Tab.noType) semError("char constant needs type char");
			con.val = t.numVal;
		} else {
			syntaxError("number or character constant expected");
		}
		check(Token.semicolon);
	}

	// VarDecl = Type ident {"," ident} ";".
	// max is the largest allowed number of variables in the current scope.
	private static void varDecl(int max, String what) {
		Struct type = type();
		check(Token.ident);
		Tab.insert(Obj.Var, t.val, type);
		checkVarLimit(max, what);
		while (sym == Token.comma) {
			scan();
			check(Token.ident);
			Tab.insert(Obj.Var, t.val, type);
			checkVarLimit(max, what);
		}
		check(Token.semicolon);
	}

	// ClassDecl = "class" ident "{" {VarDecl} "}".
	private static void classDecl() {
		check(Token.class_);
		check(Token.ident);
		Struct type = new Struct(Struct.Class);
		Tab.insert(Obj.Type, t.val, type);                 // before the body: fields may use this class
		check(Token.lbrace);
		Tab.openScope();                                   // a scope for the fields
		while (sym == Token.ident) varDecl(32768, "fields");
		type.fields  = Tab.curScope.locals;
		type.nFields = Tab.curScope.nVars;
		Tab.closeScope();
		check(Token.rbrace);
	}

	// MethodDecl = (Type | "void") ident "(" [FormPars] ")" {VarDecl} Block.
	private static void methodDecl() {
		Struct type = Tab.noType;                          // noType means "void"
		if (sym == Token.ident) {
			type = type();
			if (type != Tab.intType && type != Tab.charType && type != Tab.noType)
				semError("method type must be int or char");
		} else if (sym == Token.void_) {
			scan();
		} else {
			syntaxError("type or 'void' expected");
		}
		check(Token.ident);
		Obj meth = Tab.insert(Obj.Meth, t.val, type);
		Tab.openScope();                                   // parameters and local variables
		check(Token.lpar);
		if (sym == Token.ident) formPars();
		meth.nPars = Tab.curScope.nVars;
		check(Token.rpar);
		while (sym == Token.ident) varDecl(128, "local variables");
		meth.locals = Tab.curScope.locals;
		meth.adr = Code.pc;                                // address of the first instruction
		if (meth.name.equals("main")) Code.mainPc = Code.pc;
		Code.put(Code.enter);
		Code.put(meth.nPars);
		int enterPos = Code.pc;                            // the number of local words is patched below
		Code.put(0);
		tempBase  = Tab.curScope.nVars;
		usesTemps = false;
		curMeth = meth;
		block();
		curMeth = null;
		if (meth.type == Tab.noType) {                     // procedure: leave at the end of the body
			Code.put(Code.exit);
			Code.put(Code.return_);
		} else {                                           // function: the end must not be reached
			Code.put(Code.trap);
			Code.put(1);
		}
		int words = Tab.curScope.nVars + (usesTemps ? 2 : 0);
		if (words > 127 && Tab.curScope.nVars <= 128)      // beyond 128 the limit was reported already
			semError("method needs more than 127 local words (limit of the VM)");
		Code.put1(enterPos, words);
		Tab.closeScope();
	}

	// FormPars = Type ident {"," Type ident}.
	private static void formPars() {
		Struct type = type();
		check(Token.ident);
		Tab.insert(Obj.Var, t.val, type);
		checkVarLimit(128, "local variables");
		while (sym == Token.comma) {
			scan();
			type = type();
			check(Token.ident);
			Tab.insert(Obj.Var, t.val, type);
			checkVarLimit(128, "local variables");
		}
	}

	// Type = ident ["[" "]"].   Returns the type that is denoted.
	private static Struct type() {
		check(Token.ident);
		Obj obj = Tab.find(t.val);
		Struct type = Tab.noType;
		if (obj.kind == Obj.Type) type = obj.type;
		else if (obj != Tab.noObj) semError("type expected");
		if (sym == Token.lbrack) {
			scan();
			check(Token.rbrack);
			type = new Struct(Struct.Arr, type);
		}
		return type;
	}

	// Block = "{" {Statement} "}".
	private static void block() {
		check(Token.lbrace);
		while (sym != Token.rbrace && sym != Token.eof) statement();
		check(Token.rbrace);
	}

	// Statement = Designator ("=" Expr | ActPars | "++" | "--") ";"
	//           | "if" "(" Condition ")" Statement ["else" Statement]
	//           | "while" "(" Condition ")" Statement
	//           | "break" ";"
	//           | "return" [Expr] ";"
	//           | "read" "(" Designator ")" ";"
	//           | "print" "(" Expr ["," number] ")" ";"
	//           | Block
	//           | ";".
	private static void statement() {
		Operand x, y;
		switch (sym) {
			case Token.ident:
				x = designator();
				switch (sym) {
					case Token.assign:
						if (!isVar(x) && !erroneous(x)) semError("variable, field or array element expected");
						scan();
						y = expr();
						if (isVar(x) && !assignable(y.type, x.type)) {
							semError("incompatible types in assignment");
						} else if (isVar(x)) {
							Code.load(y);
							Code.assignTo(x);
						}
						break;
					case Token.lpar:
						if (x.kind != Operand.Meth && !erroneous(x)) semError("method expected");
						actPars(x);
						emitCall(x);
						if (x.kind == Operand.Meth && x.obj.type != Tab.noType)
							Code.put(Code.pop);                // the result is not used
						break;
					case Token.pplus:
					case Token.mminus:
						if (!isVar(x)) { if (!erroneous(x)) semError("variable, field or array element expected"); }
						else if (!isInt(x.type)) semError("operand of '++' and '--' must be of type int");
						else {
							if (x.kind == Operand.Fld || x.kind == Operand.Elem) usesTemps = true;
							Code.inc(x, sym == Token.pplus ? 1 : -1, tempBase);
						}
						scan();
						break;
					default: syntaxError("'=', '(', '++' or '--' expected");
				}
				check(Token.semicolon);
				break;
			case Token.if_: {
				scan();
				check(Token.lpar);
				Label elseLabel = new Label();             // where to go if the condition is false
				condition(elseLabel);
				check(Token.rpar);
				statement();
				if (sym == Token.else_) {                  // "else" belongs to the nearest "if"
					scan();
					Label end = new Label();
					Code.jump(end);                        // the then part skips the else part
					elseLabel.here();
					statement();
					end.here();
				} else {
					elseLabel.here();
				}
				break;
			}
			case Token.while_: {
				scan();
				check(Token.lpar);
				Label top = new Label();
				top.here();                                // the condition is tested again from here
				Label exit = new Label();
				condition(exit);
				check(Token.rpar);
				Label outer = breakLabel;
				breakLabel = exit;
				loopDepth++;
				statement();
				loopDepth--;
				breakLabel = outer;
				Code.jump(top);
				exit.here();
				break;
			}
			case Token.break_:
				scan();
				if (loopDepth == 0) semError("break outside of a loop");
				else Code.jump(breakLabel);
				check(Token.semicolon);
				break;
			case Token.return_:
				scan();
				if (startsExpr(sym)) {
					x = expr();
					if (curMeth.type == Tab.noType) semError("a void method must not return a value");
					else if (!assignable(x.type, curMeth.type)) semError("return value does not match the method type");
					else Code.load(x);
				} else if (curMeth.type != Tab.noType) {
					semError("return value expected");
				}
				Code.put(Code.exit);
				Code.put(Code.return_);
				check(Token.semicolon);
				break;
			case Token.read_:
				scan();
				check(Token.lpar);
				x = designator();
				if (!isVar(x)) { if (!erroneous(x)) semError("variable, field or array element expected"); }
				else if (!isIntOrChar(x.type)) semError("read needs a variable of type int or char");
				else {
					Code.put(x.type == Tab.charType ? Code.bread : Code.read);
					Code.assignTo(x);
				}
				check(Token.rpar);
				check(Token.semicolon);
				break;
			case Token.print_:
				scan();
				check(Token.lpar);
				x = expr();
				boolean printOk = isIntOrChar(x.type);
				if (!printOk) semError("print needs an expression of type int or char");
				else Code.load(x);
				int width = 0;
				if (sym == Token.comma) {
					scan();
					check(Token.number);
					width = t.numVal;
				}
				if (printOk) {
					Code.load(new Operand(width));
					Code.put(x.type == Tab.charType ? Code.bprint : Code.print);
				}
				check(Token.rpar);
				check(Token.semicolon);
				break;
			case Token.lbrace:    block(); break;
			case Token.semicolon: scan();  break;
			default: syntaxError("invalid start of statement");
		}
	}

	// Condition = CondTerm {"||" CondTerm}.
	// The code continues after the condition if it is true and jumps to fail if it is false.
	private static void condition(Label fail) {
		Label ok = new Label();                            // the whole condition is true
		Label next = new Label();                          // the current term is false
		condTerm(next);
		while (sym == Token.or) {
			scan();
			Code.jump(ok);                                 // a true term makes the condition true
			next.here();                                   // otherwise try the next term
			next = new Label();
			condTerm(next);
		}
		fail.merge(next);                                  // the last term false: the condition is false
		ok.here();
	}

	// CondTerm = CondFactor {"&&" CondFactor}.
	// The code continues if all factors are true and jumps to fail as soon as one is false.
	private static void condTerm(Label fail) {
		condFactor(fail);
		while (sym == Token.and) {
			scan();
			condFactor(fail);
		}
	}

	// CondFactor = Expr RelOp Expr.
	private static void condFactor(Label fail) {
		Operand x = expr();
		Code.load(x);
		int op = relop();
		Operand y = expr();
		Code.load(y);
		if (!compatible(x.type, y.type))
			semError("incompatible types in comparison");
		else if ((x.type.isRefType() || y.type.isRefType()) && op != Token.eql && op != Token.neq)
			semError("classes and arrays can only be compared with == and !=");
		Code.jump(Code.jeq + Code.inverse[compareCode(op)], fail);   // jump if the comparison is false
	}

	// Maps a relational operator token to the compare operator of the code generator.
	private static int compareCode(int token) {
		switch (token) {
			case Token.eql: return Code.eq;
			case Token.neq: return Code.ne;
			case Token.lss: return Code.lt;
			case Token.leq: return Code.le;
			case Token.gtr: return Code.gt;
			default:        return Code.ge;
		}
	}

	// RelOp = "==" | "!=" | ">" | ">=" | "<" | "<=".   Returns the operator.
	private static int relop() {
		int op = sym;
		switch (sym) {
			case Token.eql:
			case Token.neq:
			case Token.gtr:
			case Token.geq:
			case Token.lss:
			case Token.leq:
				scan();
				break;
			default:
				syntaxError("relational operator expected");
		}
		return op;
	}

	// ActPars = "(" [Expr {"," Expr}] ")".   m is the method operand being called.
	private static void actPars(Operand m) {
		check(Token.lpar);
		boolean known = (m.kind == Operand.Meth);
		Obj formal = known ? m.obj.locals : null;      // the parameters come first in locals
		int n = 0;
		if (startsExpr(sym)) {
			do {
				if (n > 0) scan();                     // the ","
				Operand ap = expr();
				Code.load(ap);                         // arguments are pushed from left to right
				n++;
				if (known && n <= m.obj.nPars) {
					if (!assignable(ap.type, formal.type)) semError("incompatible parameter type");
					formal = formal.next;
				}
			} while (sym == Token.comma);
		}
		check(Token.rpar);
		if (known && n != m.obj.nPars)
			semError("wrong number of parameters: " + m.obj.nPars + " expected, " + n + " given");
	}

	// Expr = ["-"] Term {AddOp Term}.     AddOp = "+" | "-".
	private static Operand expr() {
		boolean neg = false;
		if (sym == Token.minus) {
			scan();
			neg = true;
		}
		Operand x = term();
		if (neg) {
			if (!isInt(x.type)) semError("operand of unary '-' must be of type int");
			if (x.kind == Operand.Con) {
				x = new Operand(-x.val);               // fold the sign into the constant
			} else {
				Code.load(x);
				Code.put(Code.neg);
				x = new Operand(Operand.Stack, 0, Tab.intType);
			}
		}
		while (sym == Token.plus || sym == Token.minus) {
			int op = (sym == Token.plus) ? Code.add : Code.sub;
			scan();
			Code.load(x);                              // the left operand must be on the stack first
			Operand y = term();
			Code.load(y);
			if (!isInt(x.type) || !isInt(y.type)) semError("operands of '+' and '-' must be of type int");
			Code.put(op);
			x = new Operand(Operand.Stack, 0, Tab.intType);
		}
		return x;
	}

	// Term = Factor {MulOp Factor}.       MulOp = "*" | "/" | "%".
	private static Operand term() {
		Operand x = factor();
		while (sym == Token.times || sym == Token.slash || sym == Token.rem) {
			int op = (sym == Token.times) ? Code.mul : (sym == Token.slash) ? Code.div : Code.rem;
			scan();
			Code.load(x);
			Operand y = factor();
			Code.load(y);
			if (!isInt(x.type) || !isInt(y.type)) semError("operands of '*', '/' and '%' must be of type int");
			Code.put(op);
			x = new Operand(Operand.Stack, 0, Tab.intType);
		}
		return x;
	}

	// Factor = Designator [ActPars] | number | charCon
	//        | "new" ident ["[" Expr "]"] | "(" Expr ")".
	private static Operand factor() {
		Operand x;
		switch (sym) {
			case Token.ident:
				x = designator();
				if (sym == Token.lpar) {
					if (x.kind != Operand.Meth) {
						if (!erroneous(x)) semError("method expected");
						actPars(x);
						x = new Operand(Operand.Stack, 0, Tab.noType);
					} else {
						actPars(x);
						emitCall(x);                       // the result stays on the expression stack
						if (x.type == Tab.noType) semError("a void method has no value");
						x = new Operand(Operand.Stack, 0, x.type);
					}
				} else if (x.kind == Operand.Meth) {
					semError("method call expected");
					x = new Operand(Operand.Stack, 0, Tab.noType);
				}
				break;
			case Token.number:
				scan();
				x = new Operand(t.numVal);
				break;
			case Token.charCon:
				scan();
				x = new Operand(Operand.Con, t.numVal, Tab.charType);
				break;
			case Token.new_:
				scan();
				check(Token.ident);
				Obj obj = Tab.find(t.val);
				Struct type = Tab.noType;
				if (obj.kind == Obj.Type) type = obj.type;
				else if (obj != Tab.noObj) semError("type expected");
				if (sym == Token.lbrack) {
					scan();
					Operand size = expr();
					check(Token.rbrack);
					if (!isInt(size.type)) semError("array size must be of type int");
					Code.load(size);
					Code.put(Code.newarray);
					Code.put(type == Tab.charType ? 0 : 1);   // 0: byte array, 1: word array
					x = new Operand(Operand.Stack, 0, new Struct(Struct.Arr, type));
				} else {
					if (type != Tab.noType && type.kind != Struct.Class) {
						semError("class type expected");
						type = Tab.noType;                 // avoid follow-up errors
					}
					Code.put(Code.new_);
					Code.put2(type.nFields);
					x = new Operand(Operand.Stack, 0, type);
				}
				break;
			case Token.lpar:
				scan();
				x = expr();
				check(Token.rpar);
				break;
			default:
				syntaxError("invalid start of expression");
				x = null;                          // never reached
		}
		return x;
	}

	// Designator = ident {"." ident | "[" Expr "]"}.
	private static Operand designator() {
		check(Token.ident);
		Obj obj = Tab.find(t.val);
		Operand x;
		if (obj.kind == Obj.Con || obj.kind == Obj.Var || obj.kind == Obj.Meth) {
			x = new Operand(obj);
		} else {
			semError("variable, constant or method expected");
			x = new Operand(Operand.Stack, 0, Tab.noType);
		}
		while (sym == Token.period || sym == Token.lbrack) {
			if (sym == Token.period) {
				scan();
				check(Token.ident);
				if (x.type.kind == Struct.Class) {
					Code.load(x);                          // the address of the object
					Obj fld = Tab.findField(t.val, x.type);
					x = new Operand(Operand.Fld, 0, fld.type);
					x.adr = fld.adr;                       // the number of the field
				} else {
					if (x.type != Tab.noType) semError("class expected before '.'");
					x = new Operand(Operand.Fld, 0, Tab.noType);
				}
			} else {
				scan();
				if (x.type.kind == Struct.Arr) Code.load(x);   // the address of the array
				Operand index = expr();
				check(Token.rbrack);
				if (!isInt(index.type)) semError("array index must be of type int");
				if (x.type.kind == Struct.Arr) {
					Code.load(index);
					x = new Operand(Operand.Elem, 0, x.type.elemType);
				} else {
					if (x.type != Tab.noType) semError("array expected before '['");
					x = new Operand(Operand.Elem, 0, Tab.noType);
				}
			}
		}
		return x;
	}

	// ---------- entry point ----------

	// Parses the whole program. Stops at the first syntax error.
	public static void parse() {
		errors    = 0;
		t         = null;
		la        = null;
		curMeth   = null;
		loopDepth = 0;
		breakLabel = null;
		Code.init();                     // empty code buffer
		Tab.init();                      // universe scope with the predeclared names
		scan();                          // load the first lookahead token
		try {
			program();
			check(Token.eof);
			checkMain();
		} catch (Abort e) {
			// error already reported
		}
	}
}
