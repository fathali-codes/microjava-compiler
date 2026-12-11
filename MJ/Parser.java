/* MicroJava Parser
   ================
   Recursive descent parser: one method per grammar rule.
   Step A: infrastructure, declarations, method headers, blocks.
   Step B: expressions, designators and simple statements.
   Step C: if / while statements and conditions.
   Step D: declarations are entered into the symbol table (Tab).
----------------------------------------------------------------------*/

package MJ;

public class Parser {
	public static int errors;          // number of syntax and semantic errors

	private static Token t;            // last recognized token
	private static Token la;           // lookahead token (not yet recognized)
	private static int   sym;          // kind of the lookahead token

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
		block();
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
		switch (sym) {
			case Token.ident:
				designator();
				switch (sym) {
					case Token.assign: scan(); expr();   break;
					case Token.lpar:   actPars();        break;
					case Token.pplus:  scan();           break;
					case Token.mminus: scan();           break;
					default: syntaxError("'=', '(', '++' or '--' expected");
				}
				check(Token.semicolon);
				break;
			case Token.if_:
				scan();
				check(Token.lpar);
				condition();
				check(Token.rpar);
				statement();
				if (sym == Token.else_) {          // "else" belongs to the nearest "if"
					scan();
					statement();
				}
				break;
			case Token.while_:
				scan();
				check(Token.lpar);
				condition();
				check(Token.rpar);
				statement();
				break;
			case Token.break_:
				scan();
				check(Token.semicolon);
				break;
			case Token.return_:
				scan();
				if (startsExpr(sym)) expr();
				check(Token.semicolon);
				break;
			case Token.read_:
				scan();
				check(Token.lpar);
				designator();
				check(Token.rpar);
				check(Token.semicolon);
				break;
			case Token.print_:
				scan();
				check(Token.lpar);
				expr();
				if (sym == Token.comma) {
					scan();
					check(Token.number);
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
	private static void condition() {
		condTerm();
		while (sym == Token.or) {
			scan();
			condTerm();
		}
	}

	// CondTerm = CondFactor {"&&" CondFactor}.
	private static void condTerm() {
		condFactor();
		while (sym == Token.and) {
			scan();
			condFactor();
		}
	}

	// CondFactor = Expr RelOp Expr.
	private static void condFactor() {
		expr();
		relop();
		expr();
	}

	// RelOp = "==" | "!=" | ">" | ">=" | "<" | "<=".
	private static void relop() {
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
	}

	// ActPars = "(" [Expr {"," Expr}] ")".
	private static void actPars() {
		check(Token.lpar);
		if (startsExpr(sym)) {
			expr();
			while (sym == Token.comma) {
				scan();
				expr();
			}
		}
		check(Token.rpar);
	}

	// Expr = ["-"] Term {AddOp Term}.     AddOp = "+" | "-".
	private static void expr() {
		if (sym == Token.minus) scan();
		term();
		while (sym == Token.plus || sym == Token.minus) {
			scan();
			term();
		}
	}

	// Term = Factor {MulOp Factor}.       MulOp = "*" | "/" | "%".
	private static void term() {
		factor();
		while (sym == Token.times || sym == Token.slash || sym == Token.rem) {
			scan();
			factor();
		}
	}

	// Factor = Designator [ActPars] | number | charCon
	//        | "new" ident ["[" Expr "]"] | "(" Expr ")".
	private static void factor() {
		switch (sym) {
			case Token.ident:
				designator();
				if (sym == Token.lpar) actPars();
				break;
			case Token.number:
			case Token.charCon:
				scan();
				break;
			case Token.new_:
				scan();
				check(Token.ident);
				if (sym == Token.lbrack) {
					scan();
					expr();
					check(Token.rbrack);
				}
				break;
			case Token.lpar:
				scan();
				expr();
				check(Token.rpar);
				break;
			default:
				syntaxError("invalid start of expression");
		}
	}

	// Designator = ident {"." ident | "[" Expr "]"}.
	private static void designator() {
		check(Token.ident);
		while (sym == Token.period || sym == Token.lbrack) {
			if (sym == Token.period) {
				scan();
				check(Token.ident);
			} else {
				scan();
				expr();
				check(Token.rbrack);
			}
		}
	}

	// ---------- entry point ----------

	// Parses the whole program. Stops at the first syntax error.
	public static void parse() {
		errors = 0;
		t  = null;
		la = null;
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
