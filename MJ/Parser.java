/* MicroJava Parser
   ================
   Recursive descent parser: one method per grammar rule.
   Step A: infrastructure, declarations, method headers, blocks.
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
		System.out.println("-- line " + la.line + ", col " + la.col + ": " + msg);
		errors++;
	}

	// Reports a syntax error and stops parsing.
	private static void syntaxError(String msg) {
		error(msg);
		throw new Abort();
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

	// Statement (so far only ";" and nested blocks; the rest comes in the next steps).
	private static void statement() {
		switch (sym) {
			case Token.semicolon: scan();  break;
			case Token.lbrace:    block(); break;
			default: syntaxError("invalid start of statement");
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
