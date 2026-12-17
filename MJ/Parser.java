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
   Step I: recovery from syntax errors by repairing the token stream (see parse()).
----------------------------------------------------------------------*/

package MJ;

import java.util.*;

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

	// ---------- token stream, modes and messages ----------

	private static ArrayList<Token> toks;  // the tokens of the program; the last one is the end of file
	private static int pos;                // index of the next token to read
	private static int laIdx;              // index of the lookahead token
	private static boolean trial;          // true: we only test whether the tokens can be parsed
	private static int semCount;           // number of semantic errors found in a trial run
	private static final LinkedHashSet<String> unknownNames = new LinkedHashSet<>();   // names that were "not found" in a trial run
	private static boolean parsing;        // is parse() running?
	private static boolean skipMainCheck;  // after a syntax error "main not found" might be a false alarm

	// A message with the position it belongs to; messages are printed sorted by position.
	private static class Msg {
		int line, col, seq;
		String text;
		Msg(int line, int col, int seq, String text) { this.line = line; this.col = col; this.seq = seq; this.text = text; }
	}
	private static final ArrayList<Msg> messages = new ArrayList<>();   // messages of the last real run
	private static int seqNo;

	// Thrown at the first syntax error. index is the position of the offending token.
	private static class SyntaxFail extends RuntimeException {
		final int index;
		final String msg;
		SyntaxFail(int index, String msg) { super(msg, null, false, false); this.index = index; this.msg = msg; }
	}

	// ---------- helper methods ----------

	// Moves one token forward: la becomes t, and a new la is read.
	private static void scan() {
		t     = la;
		laIdx = Math.min(pos, toks.size() - 1);
		la    = toks.get(laIdx);
		pos++;
		sym   = la.kind;
	}

	// Recognizes the expected token kind or reports a syntax error.
	private static void check(int expected) {
		if (sym == expected) scan();
		else syntaxError(tokenText[expected] + " expected");
	}

	// Records an error at the position of the given token (or without position if at is null).
	// In a trial run it is only counted; outside of parse() it is printed at once.
	private static void report(Token at, String msg) {
		if (trial) {
			semCount++;
			if (msg.endsWith(" not found") || msg.endsWith(" is not a field"))
				unknownNames.add(msg.substring(0, msg.indexOf(' ')));
		} else if (!parsing) {
			System.out.println(at == null ? "-- " + msg : "-- line " + at.line + ", col " + at.col + ": " + msg);
			errors++;
		} else {
			messages.add(new Msg(at == null ? -1 : at.line, at == null ? -1 : at.col, seqNo++, msg));
		}
	}

	// A semantic error at the position of the lookahead token (used for "main").
	public static void error(String msg) {
		report(la, msg);
	}

	// A semantic error at the position of the last recognized token
	// (usually the name that has just been read). Parsing goes on.
	public static void semError(String msg) {
		report(t, msg);
	}

	// Reports a too-large number of declared variables once.
	private static void checkVarLimit(int max, String what) {
		if (Tab.curScope.nVars == max + 1) semError("too many " + what);
	}

	// A syntax error stops the parser at once. parse() then tries to repair the token stream.
	private static void syntaxError(String msg) {
		throw new SyntaxFail(laIdx, msg);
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
		while (sym != Token.lbrace && sym != Token.void_ && sym != Token.eof) {
			switch (sym) {
				case Token.final_: constDecl(); break;
				case Token.ident:  varDecl(32768, "global variables"); break;
				case Token.class_: classDecl(); break;
				default: syntaxError("declaration or '{' expected");
			}
		}
		check(Token.lbrace);
		while (sym != Token.rbrace && sym != Token.eof) {
			if (sym == Token.ident || sym == Token.void_) methodDecl();
			else syntaxError("method declaration expected");
		}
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
		Tab.newMethod();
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
	// A "void" cannot start a statement: it is the start of the next method (a "}" is missing).
	private static void block() {
		check(Token.lbrace);
		while (sym != Token.rbrace && sym != Token.eof && sym != Token.void_) statement();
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

	// ---------- running the parser; recovery by repairing the token stream ----------

	private static final class Result {
		SyntaxFail fail;     // null if the whole program could be parsed
		int sem;             // number of semantic errors (counted in trial runs)
	}

	// Runs the parser on the given tokens. A trial run only counts semantic errors and prints nothing.
	private static Result run(ArrayList<Token> list, boolean isTrial) {
		toks       = list;
		trial      = isTrial;
		semCount   = 0;
		unknownNames.clear();
		pos        = 0;
		t          = null;
		la         = null;
		curMeth    = null;
		loopDepth  = 0;
		breakLabel = null;
		if (!isTrial) messages.clear();
		Code.init();                     // empty code buffer
		Tab.init();                      // universe scope with the predeclared names
		Result r = new Result();
		try {
			scan();                      // load the first lookahead token
			program();
			check(Token.eof);
			if (!skipMainCheck) checkMain();
		} catch (SyntaxFail f) {
			r.fail = f;
		}
		r.sem = semCount;
		return r;
	}

	// --- the kinds of repairs that are tried at a syntax error
	private static final int INS = 0, DEL = 1, REP = 2, SWAP = 3;
	private static final boolean DEBUG = System.getProperty("mj.debug") != null;
	private static final int MAX_REPAIRS = 40;
	private static final long TIME_LIMIT = 4_000_000_000L;    // nanoseconds for all repair attempts of one program

	private static final int[] SMALL = {Token.semicolon, Token.comma, Token.lpar, Token.rpar,
		Token.lbrack, Token.rbrack, Token.lbrace, Token.rbrace};
	private static final int[] OTHER_PUNCT = {Token.assign, Token.period, Token.plus, Token.minus, Token.times,
		Token.slash, Token.rem, Token.eql, Token.neq, Token.lss, Token.leq, Token.gtr, Token.geq, Token.and,
		Token.or, Token.pplus, Token.mminus};
	private static final int[] KEYWORDS = {Token.if_, Token.else_, Token.while_, Token.return_, Token.break_,
		Token.read_, Token.print_, Token.new_, Token.void_, Token.class_, Token.final_, Token.program_};

	// One possible repair of the token stream.
	private static final class Edit {
		int type, at, cost;
		int n = 1;                                            // DEL: number of tokens that are deleted
		Token tok;
		Edit(int type, int at, Token tok, int cost) { this.type = type; this.at = at; this.tok = tok; this.cost = cost; }
	}

	// A token for repairs; it gets the position of the token it is placed before.
	private static Token make(int kind, String val, int numVal, Token where) {
		Token k = new Token();
		k.kind = kind;
		k.val = val;
		k.numVal = numVal;
		k.line = where.line;
		k.col = where.col;
		return k;
	}

	private static Token punct(int kind, Token where) {
		return make(kind, tokenText[kind].replace("'", ""), 0, where);
	}

	// The names of all classes declared in the program (a missing type may be one of them).
	private static ArrayList<String> classNames(ArrayList<Token> cur) {
		ArrayList<String> names = new ArrayList<>();
		for (int i = 0; i + 1 < cur.size(); i++)
			if (cur.get(i).kind == Token.class_ && cur.get(i + 1).kind == Token.ident && !names.contains(cur.get(i + 1).val))
				names.add(cur.get(i + 1).val);
		return names;
	}

	// The names that occur at least twice in the program (a deleted name usually occurs elsewhere too).
	private static ArrayList<String> vocabulary(ArrayList<Token> cur) {
		HashMap<String, Integer> count = new HashMap<>();
		ArrayList<String> order = new ArrayList<>();
		for (Token k : cur)
			if (k.kind == Token.ident && !k.val.equals("?")) {
				if (!count.containsKey(k.val)) order.add(k.val);
				count.merge(k.val, 1, Integer::sum);
			}
		ArrayList<String> result = new ArrayList<>();
		for (String n : order) if (count.get(n) >= 2) result.add(n);
		return result;
	}

	// All repairs that are tried when the parser stops at token f: insert, delete, replace or swap
	// one token near f. "?" and the number 0 are placeholders for a missing name or number.
	private static ArrayList<Edit> candidates(ArrayList<Token> cur, int f) {
		ArrayList<Edit> list = new ArrayList<>();
		ArrayList<String> classes = classNames(cur);
		int low = Math.max(0, f - 4);
		for (int p = f; p >= low; p--) {                       // insertions: all kinds close to f, few kinds farther away
			Token where = cur.get(p);
			boolean close = f - p <= 1;
			for (int k : SMALL) list.add(new Edit(INS, p, punct(k, where), 1));
			list.add(new Edit(INS, p, make(Token.ident, "int", 0, where), 4));
			list.add(new Edit(INS, p, make(Token.ident, "char", 0, where), 4));
			list.add(new Edit(INS, p, make(Token.ident, "?", 0, where), 4));
			for (String c : classes) list.add(new Edit(INS, p, make(Token.ident, c, 0, where), 4));
			if (close) {
				for (int k : OTHER_PUNCT) list.add(new Edit(INS, p, punct(k, where), 1));
				for (int k : KEYWORDS) list.add(new Edit(INS, p, punct(k, where), 4));
				list.add(new Edit(INS, p, make(Token.number, "0", 0, where), 4));
				list.add(new Edit(INS, p, make(Token.charCon, "' '", 32, where), 4));
			}
		}
		// A bracket that was forgotten long before the parser notices it: ")" and "]" at any of the last
		// 12 tokens, "}" after a ";" or brace (a class swallows the following declarations), "{" after ")".
		for (int p = f - 2; p >= Math.max(0, f - 60); p--) {
			Token where = cur.get(p);
			int prev = p > 0 ? cur.get(p - 1).kind : -1;
			if (f - p > 4) {                                   // (closer to f the standard insertions above are enough)
				if (f - p <= 24) {
					list.add(new Edit(INS, p, punct(Token.rpar, where), 1));
					list.add(new Edit(INS, p, punct(Token.rbrack, where), 1));
				}
				if (prev == Token.semicolon || prev == Token.rbrace || prev == Token.lbrace)
					list.add(new Edit(INS, p, punct(Token.rbrace, where), 1));
				if (prev == Token.rpar || prev == Token.else_)
					list.add(new Edit(INS, p, punct(Token.lbrace, where), 1));
			}
			if (f - p <= 12) {
				list.add(new Edit(INS, p, punct(Token.assign, where), 1));
				if (prev == Token.semicolon || prev == Token.lbrace || prev == Token.rbrace
				    || prev == Token.rpar || prev == Token.else_)               // the start of a statement
					for (int k : new int[] {Token.return_, Token.print_, Token.read_, Token.break_, Token.while_, Token.if_})
						list.add(new Edit(INS, p, punct(k, where), 4));
			}
		}
		for (int p = f; p >= low; p--)                         // deletions
			if (cur.get(p).kind != Token.eof) list.add(new Edit(DEL, p, null, 2));
		for (int p = f; p >= Math.max(0, f - 1); p--)          // deleting 2 or 3 tokens in a row (junk)
			for (int n = 2; n <= 3 && p + n < cur.size(); n++) {
				boolean ok = true;
				for (int q = p; q < p + n; q++) if (cur.get(q).kind == Token.eof) ok = false;
				if (!ok) break;
				Edit e = new Edit(DEL, p, null, 1 + n);
				e.n = n;
				list.add(e);
			}
		for (int p = f; p >= Math.max(0, f - 1); p--) {        // replacements
			if (cur.get(p).kind == Token.eof) continue;
			Token where = cur.get(p);
			for (int k : SMALL) list.add(new Edit(REP, p, punct(k, where), 3));
			for (int k : OTHER_PUNCT) list.add(new Edit(REP, p, punct(k, where), 3));
			for (int k : KEYWORDS) list.add(new Edit(REP, p, punct(k, where), 3));
			list.add(new Edit(REP, p, make(Token.ident, "int", 0, where), 3));
			list.add(new Edit(REP, p, make(Token.ident, "char", 0, where), 3));
			list.add(new Edit(REP, p, make(Token.ident, "?", 0, where), 3));
			for (String c : classes) list.add(new Edit(REP, p, make(Token.ident, c, 0, where), 3));
			list.add(new Edit(REP, p, make(Token.number, "0", 0, where), 3));
		}
		for (int p = f; p >= Math.max(0, f - 3); p--)          // swap two neighbours (also the offending token and the next one)
			if (p + 1 < cur.size() && cur.get(p).kind != Token.eof && cur.get(p + 1).kind != Token.eof)
				list.add(new Edit(SWAP, p, null, 2));
		return list;
	}

	private static ArrayList<Token> apply(ArrayList<Token> cur, Edit e) {
		ArrayList<Token> c = new ArrayList<>(cur);
		switch (e.type) {
			case INS:  c.add(e.at, e.tok); break;
			case DEL:  for (int q = 0; q < e.n; q++) c.remove(e.at); break;
			case REP:  c.set(e.at, e.tok); break;
			default: {
				Token a = c.get(e.at);
				c.set(e.at, c.get(e.at + 1));
				c.set(e.at + 1, a);
			}
		}
		return c;
	}

	// The index in the original token stream that belongs to index j of the repaired stream.
	private static int toOriginal(Edit e, int j) {
		if (e.type == INS) return j > e.at ? j - 1 : j;
		if (e.type == DEL) return j >= e.at ? j + e.n : j;
		return j;
	}

	// Tries all repairs and returns the best one, or null if none gets past the offending token f.
	// Best = the parser gets farthest; then the fewest semantic errors; then the cheapest repair.
	private static Edit findRepair(ArrayList<Token> cur, int f, long deadline, int baseSem) {
		Edit best = null;
		int bestFar = 0, bestSem = 0;
		for (Edit e : candidates(cur, f)) {
			if (System.nanoTime() > deadline) break;
			if (best != null && bestFar == Integer.MAX_VALUE && bestSem <= baseSem && best.cost == 1) break;   // nothing can beat this
			Result r = run(apply(cur, e), true);
			int far = (r.fail == null) ? Integer.MAX_VALUE : toOriginal(e, r.fail.index);
			if (far <= f) continue;                            // the offending token must be passed
			if (best == null || far > bestFar
			    || (far == bestFar && (r.sem < bestSem || (r.sem == bestSem && e.cost < best.cost)))) {
				best = e;
				bestFar = far;
				bestSem = r.sem;
			}
		}
		// Names that are still "not found" after the best repair may be the name that is missing here:
		// try to insert or substitute each of them at the offending token. It is taken only if it
		// gets as far and has fewer semantic errors.
		if (best != null && System.nanoTime() < deadline) {
			run(apply(cur, best), true);
			ArrayList<String> names = new ArrayList<>(unknownNames);
			if (!(bestFar == Integer.MAX_VALUE && bestSem <= baseSem))     // the best repair is not perfect:
				for (String n : vocabulary(cur)) if (!names.contains(n)) names.add(n);   // try the names of the program as well
			for (String n : names) {
				for (int p = f; p >= Math.max(0, f - 6); p--) {
					for (int type = INS; type <= REP; type++) {
						if (System.nanoTime() >= deadline) return best;
						if (type == REP && cur.get(p).kind == Token.eof) continue;
						Edit e = new Edit(type, p, make(Token.ident, n, 0, cur.get(p)), type == INS ? 4 : 3);
						Result r = run(apply(cur, e), true);
						int far = (r.fail == null) ? Integer.MAX_VALUE : toOriginal(e, r.fail.index);
						if (far > f && (far > bestFar || (far == bestFar && r.sem < bestSem))) {
							best = e;
							bestFar = far;
							bestSem = r.sem;
						}
					}
				}
			}
		}
		return best;
	}

	// ---------- entry point ----------

	// Parses the whole program, checks it and generates the code.
	// If a syntax error stops the parser, the token stream is repaired (one token is inserted,
	// deleted, replaced or swapped; the repair that works best is chosen by trying them all),
	// and the parser is started again to find the next error. All messages are printed sorted by position.
	public static void parse() {
		parsing = true;
		errors  = 0;
		seqNo   = 0;
		messages.clear();

		ArrayList<Token> tokens = new ArrayList<>();           // read the whole program first
		Scanner.collect = true;
		Scanner.collected.clear();
		Token k;
		do {
			k = Scanner.next();
			tokens.add(k);
		} while (k.kind != Token.eof);
		Scanner.collect = false;
		ArrayList<Msg> all = new ArrayList<>();
		for (Object[] c : Scanner.collected) all.add(new Msg((Integer) c[0], (Integer) c[1], seqNo++, (String) c[2]));

		skipMainCheck = false;
		Result r = run(tokens, false);
		int counted = 0;                                       // syntax messages
		if (r.fail != null) {
			messages.clear();
			skipMainCheck = true;
			ArrayList<Token> cur = new ArrayList<>(tokens);
			long deadline = System.nanoTime() + TIME_LIMIT;
			int repairs = 0, lastFail = -100;
			while (r.fail != null && repairs < MAX_REPAIRS) {
				if (repairs > 0 && System.nanoTime() >= deadline) break;
				int f = r.fail.index;
				if (f - lastFail >= 3) {                       // a failure right after a repair is a follow-up error
					all.add(new Msg(cur.get(f).line, cur.get(f).col, seqNo++, r.fail.msg));
					counted++;
				}
				lastFail = f;
				Edit best = findRepair(cur, f, deadline, r.sem);
				if (DEBUG) System.err.println("[repair] failure at token " + f + " '" + cur.get(f).val + "' (" + r.fail.msg + ") -> "
					+ (best == null ? "skip token" : new String[] {"insert", "delete", "replace", "swap"}[best.type] + " at " + best.at
					+ (best.tok != null ? " '" + best.tok.val + "'" : "")));
				if (best != null) cur = apply(cur, best);
				else if (cur.get(f).kind != Token.eof) cur.remove(f);    // nothing helps: skip the token
				else break;                                    // nothing can be done at the end of the file
				repairs++;
				r = run(cur, true);
			}
			if (r.fail != null) {                              // gave up
				int f = r.fail.index;
				if (f - lastFail >= 3 && lastFail != f) {
					all.add(new Msg(cur.get(f).line, cur.get(f).col, seqNo++, r.fail.msg));
					counted++;
				}
				if (System.nanoTime() >= deadline) {
					all.add(new Msg(cur.get(f).line, cur.get(f).col, seqNo++, "syntax recovery time limit reached"));
					counted++;
				} else if (repairs >= MAX_REPAIRS) {
					all.add(new Msg(cur.get(f).line, cur.get(f).col, seqNo++, "too many errors, compilation stopped"));
					counted++;
				}
				messages.clear();
			} else {
				r = run(cur, false);                           // the repaired program: semantic errors
				if (r.fail != null) {
					all.add(new Msg(cur.get(r.fail.index).line, cur.get(r.fail.index).col, seqNo++, r.fail.msg));
					counted++;
				}
			}
		}
		all.addAll(messages);
		Collections.sort(all, new Comparator<Msg>() {
			public int compare(Msg a, Msg b) {
				int la = a.line < 0 ? Integer.MAX_VALUE : a.line, lb = b.line < 0 ? Integer.MAX_VALUE : b.line;
				if (la != lb) return Integer.compare(la, lb);
				if (a.col != b.col) return Integer.compare(a.col, b.col);
				return Integer.compare(a.seq, b.seq);
			}
		});
		for (Msg m : all)
			System.out.println(m.line < 0 ? "-- " + m.text : "-- line " + m.line + ", col " + m.col + ": " + m.text);
		errors  = counted + messages.size();
		parsing = false;
		trial   = false;
	}
}
