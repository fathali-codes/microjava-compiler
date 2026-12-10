/* MicroJava Parser
   ================
   Recursive descent parser: one method per grammar rule.
   Step A: infrastructure, declarations, method headers, blocks.
   Step B: expressions, designators and simple statements.
   Step C: if / while statements and conditions.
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
		while (sym != Token.lbrace && sym != Token.eof) {
			switch (sym) {
				case Token.final_: constDecl(); break;
				case Token.ident:  varDecl();   break;
				case Token.class_: classDecl(); break;
				default: syntaxError("declaration or '{' expected");
			}
		}
		check(Token.lbrace);
		while (sym == Token.ident || sym == Token.void_) methodDecl();
		check(Token.rbrace);
	}

	// ConstDecl = "final" Type ident "=" (number | charCon) ";".
	private static void constDecl() {
		check(Token.final_);
		type();
		check(Token.ident);
		check(Token.assign);
		if (sym == Token.number || sym == Token.charCon) scan();
		else syntaxError("number or character constant expected");
		check(Token.semicolon);
	}

	// VarDecl = Type ident {"," ident} ";".
	private static void varDecl() {
		type();
		check(Token.ident);
		while (sym == Token.comma) {
			scan();
			check(Token.ident);
		}
		check(Token.semicolon);
	}

	// ClassDecl = "class" ident "{" {VarDecl} "}".
	private static void classDecl() {
		check(Token.class_);
		check(Token.ident);
		check(Token.lbrace);
		while (sym == Token.ident) varDecl();
		check(Token.rbrace);
	}

	// MethodDecl = (Type | "void") ident "(" [FormPars] ")" {VarDecl} Block.
	private static void methodDecl() {
		if (sym == Token.ident) type();
		else if (sym == Token.void_) scan();
		else syntaxError("type or 'void' expected");
		check(Token.ident);
		check(Token.lpar);
		if (sym == Token.ident) formPars();
		check(Token.rpar);
		while (sym == Token.ident) varDecl();
		block();
	}

	// FormPars = Type ident {"," Type ident}.
	private static void formPars() {
		type();
		check(Token.ident);
		while (sym == Token.comma) {
			scan();
			type();
			check(Token.ident);
		}
	}

	// Type = ident ["[" "]"].
	private static void type() {
		check(Token.ident);
		if (sym == Token.lbrack) {
			scan();
			check(Token.rbrack);
		}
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
		scan();                          // load the first lookahead token
		try {
			program();
			check(Token.eof);
		} catch (Abort e) {
			// error already reported
		}
	}
}
