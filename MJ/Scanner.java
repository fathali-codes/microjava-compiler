/* MicroJava Scanner
   =================
   Step A: character reading with line/column tracking,
           whitespace skipping, end of file, single-character tokens.
   Step B: names, keywords and numbers.
   Step C: character constants, two-character operators, comments.
----------------------------------------------------------------------*/

package MJ;

import java.io.*;
import java.util.HashMap;

public class Scanner {
	private static final char eofCh = '\u0080';  // returned by nextCh() at end of input
	private static final char eol   = '\n';

	private static Reader in;    // source of characters
	private static char   ch;    // lookahead: the next character not yet consumed
	private static int    line;  // line of ch (starts at 1)
	private static int    col;   // column of ch (starts at 1)

	public static int errors;    // number of lexical errors found so far

	// Maps each keyword to its token kind.
	private static final HashMap<String, Integer> keywords = new HashMap<>();
	static {
		keywords.put("break",   Token.break_);
		keywords.put("class",   Token.class_);
		keywords.put("else",    Token.else_);
		keywords.put("final",   Token.final_);
		keywords.put("if",      Token.if_);
		keywords.put("new",     Token.new_);
		keywords.put("print",   Token.print_);
		keywords.put("program", Token.program_);
		keywords.put("read",    Token.read_);
		keywords.put("return",  Token.return_);
		keywords.put("void",    Token.void_);
		keywords.put("while",   Token.while_);
	}

	// Prepares the scanner to read from r and loads the first character.
	public static void init(Reader r) {
		in     = r;
		line   = 1;
		col    = 0;
		errors = 0;
		nextCh();
	}

	// Reads the next character into ch and updates line and col.
	private static void nextCh() {
		try {
			int c = in.read();
			col++;
			if (c == -1) {
				ch = eofCh;
			} else {
				ch = (char) c;
				if (ch == eol) {
					line++;
					col = 0;
				}
			}
		} catch (IOException e) {
			ch = eofCh;
		}
	}

	private static boolean isLetter(char c) {
		return (c >= 'a' && c <= 'z') || (c >= 'A' && c <= 'Z');
	}

	private static boolean isDigit(char c) {
		return c >= '0' && c <= '9';
	}

	public static boolean collect;                                                  // true: keep the messages instead of printing them
	public static final java.util.ArrayList<Object[]> collected = new java.util.ArrayList<>();   // {line, col, text}

	// Reports a lexical error at the position of token t.
	private static void error(Token t, String msg) {
		if (collect) collected.add(new Object[] {t.line, t.col, msg});
		else System.out.println("-- line " + t.line + ", col " + t.col + ": " + msg);
		errors++;
	}

	// Sets kind and text of token t.
	private static void set(Token t, int kind, String val) {
		t.kind = kind;
		t.val  = val;
	}

	// ident = letter {letter | digit | '_'}.  Also recognizes keywords.
	private static void readName(Token t) {
		StringBuilder sb = new StringBuilder();
		while (isLetter(ch) || isDigit(ch) || ch == '_') {
			sb.append(ch);
			nextCh();
		}
		t.val = sb.toString();
		Integer k = keywords.get(t.val);
		t.kind = (k != null) ? k : Token.ident;
	}

	// number = digit {digit}.
	private static void readNumber(Token t) {
		StringBuilder sb = new StringBuilder();
		while (isDigit(ch)) {
			sb.append(ch);
			nextCh();
		}
		t.val  = sb.toString();
		t.kind = Token.number;
		try {
			t.numVal = Integer.parseInt(t.val);
		} catch (NumberFormatException e) {
			t.numVal = 0;
			error(t, "number too large");
		}
	}

	// charCon = "'" char "'".  char is any character except '\'' ;
	// the escapes \r, \n and \t are also allowed.
	private static void readCharCon(Token t) {
		t.kind = Token.charCon;
		StringBuilder sb = new StringBuilder();
		sb.append(ch);                        // opening quote
		nextCh();
		if (ch == '\'') {                     // empty constant: ''
			error(t, "empty character constant");
		} else if (ch == eol || ch == eofCh) {
			error(t, "unterminated character constant");
			t.val = sb.toString();
			return;
		} else if (ch == '\\') {              // escape sequence
			sb.append(ch);
			nextCh();
			switch (ch) {
				case 'n': t.numVal = '\n'; break;
				case 'r': t.numVal = '\r'; break;
				case 't': t.numVal = '\t'; break;
				default:  error(t, "illegal escape sequence");
			}
			if (ch != eol && ch != eofCh) {
				sb.append(ch);
				nextCh();
			}
		} else {                              // ordinary character
			t.numVal = ch;
			sb.append(ch);
			nextCh();
		}
		if (ch == '\'') {                     // closing quote
			sb.append(ch);
			nextCh();
		} else {
			error(t, "missing ' at end of character constant");
		}
		t.val = sb.toString();
	}

	// Returns the next token from the input.
	public static Token next() {
		while (ch <= ' ') nextCh();          // skip blanks, tabs, line ends
		Token t = new Token();
		t.line = line;
		t.col  = col;
		if (isLetter(ch)) {
			readName(t);
		} else if (isDigit(ch)) {
			readNumber(t);
		} else if (ch == '\'') {
			readCharCon(t);
		} else {
			switch (ch) {
				// --- single-character tokens
				case ';': nextCh(); set(t, Token.semicolon, ";"); break;
				case ',': nextCh(); set(t, Token.comma,     ","); break;
				case '.': nextCh(); set(t, Token.period,    "."); break;
				case '(': nextCh(); set(t, Token.lpar,      "("); break;
				case ')': nextCh(); set(t, Token.rpar,      ")"); break;
				case '[': nextCh(); set(t, Token.lbrack,    "["); break;
				case ']': nextCh(); set(t, Token.rbrack,    "]"); break;
				case '{': nextCh(); set(t, Token.lbrace,    "{"); break;
				case '}': nextCh(); set(t, Token.rbrace,    "}"); break;
				case '*': nextCh(); set(t, Token.times,     "*"); break;
				case '%': nextCh(); set(t, Token.rem,       "%"); break;


				// --- tokens with one or two characters: look at the next character
				case '+':
					nextCh();
					if (ch == '+') { nextCh(); set(t, Token.pplus, "++"); }
					else           { set(t, Token.plus, "+"); }
					break;
				case '-':
					nextCh();
					if (ch == '-') { nextCh(); set(t, Token.mminus, "--"); }
					else           { set(t, Token.minus, "-"); }
					break;
				case '=':
					nextCh();
					if (ch == '=') { nextCh(); set(t, Token.eql, "=="); }
					else           { set(t, Token.assign, "="); }
					break;
				case '<':
					nextCh();
					if (ch == '=') { nextCh(); set(t, Token.leq, "<="); }
					else           { set(t, Token.lss, "<"); }
					break;
				case '>':
					nextCh();
					if (ch == '=') { nextCh(); set(t, Token.geq, ">="); }
					else           { set(t, Token.gtr, ">"); }
					break;
				case '!':
					nextCh();
					if (ch == '=') { nextCh(); set(t, Token.neq, "!="); }
					else           { set(t, Token.none, "!"); }   // a lone '!' is illegal
					break;
				case '&':
					nextCh();
					if (ch == '&') { nextCh(); set(t, Token.and, "&&"); }
					else           { set(t, Token.none, "&"); }   // a lone '&' is illegal
					break;
				case '|':
					nextCh();
					if (ch == '|') { nextCh(); set(t, Token.or, "||"); }
					else           { set(t, Token.none, "|"); }   // a lone '|' is illegal
					break;

				// --- '/' is a division or the start of a comment
				case '/':
					nextCh();
					if (ch == '/') {                       // comment: skip to end of line
						while (ch != eol && ch != eofCh) nextCh();
						return next();                     // the real token comes after it
					}
					set(t, Token.slash, "/");
					break;

				// --- end of file and illegal characters
				case eofCh: t.kind = Token.eof; break;     // do not read past the end
				default:    set(t, Token.none, String.valueOf(ch)); nextCh(); break;
			}
		}
		return t;
	}
}
