/* MicroJava Scanner
   =================
   Step A: character reading with line/column tracking,
           whitespace skipping, end of file, single-character tokens.
   Step B: names, keywords and numbers.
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

	// Reports a lexical error at the position of token t.
	private static void error(Token t, String msg) {
		System.out.println("-- line " + t.line + ", col " + t.col + ": " + msg);
		errors++;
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
		} else {
			char first = ch;                  // the character this token starts with
			switch (ch) {
				case ';': t.kind = Token.semicolon; nextCh(); break;
				case ',': t.kind = Token.comma;     nextCh(); break;
				case '.': t.kind = Token.period;    nextCh(); break;
				case '(': t.kind = Token.lpar;      nextCh(); break;
				case ')': t.kind = Token.rpar;      nextCh(); break;
				case '[': t.kind = Token.lbrack;    nextCh(); break;
				case ']': t.kind = Token.rbrack;    nextCh(); break;
				case '{': t.kind = Token.lbrace;    nextCh(); break;
				case '}': t.kind = Token.rbrace;    nextCh(); break;
				case '*': t.kind = Token.times;     nextCh(); break;
				case '%': t.kind = Token.rem;       nextCh(); break;
				case eofCh: t.kind = Token.eof;     break;      // do not read past the end
				default:  t.kind = Token.none;      nextCh(); break;  // illegal character
			}
			if (t.kind != Token.eof) t.val = String.valueOf(first);
		}
		return t;
	}
}
