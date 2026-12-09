/* MicroJava Scanner
   =================
   Step A: character reading with line/column tracking,
           whitespace skipping, end of file, single-character tokens.
----------------------------------------------------------------------*/

package MJ;

import java.io.*;

public class Scanner {
	private static final char eofCh = '\u0080';  // returned by nextCh() at end of input
	private static final char eol   = '\n';

	private static Reader in;    // source of characters
	private static char   ch;    // lookahead: the next character not yet consumed
	private static int    line;  // line of ch (starts at 1)
	private static int    col;   // column of ch (starts at 1)

	// Prepares the scanner to read from r and loads the first character.
	public static void init(Reader r) {
		in   = r;
		line = 1;
		col  = 0;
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

	// Returns the next token from the input.
	public static Token next() {
		while (ch <= ' ') nextCh();          // skip blanks, tabs, line ends
		Token t = new Token();
		t.line = line;
		t.col  = col;
		char first = ch;                      // the character this token starts with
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
		return t;
	}
}
