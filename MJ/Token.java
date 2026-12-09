/* MicroJava Scanner Token  (HM 23-10-02)
   =======================
   Original: https://ssw.jku.at/CompilerBuch/code/Token.java
   Added: token kind constants (from Appendix B of the course material).
----------------------------------------------------------------------*/

package MJ;

public class Token {
	public int    kind;       // token kind
	public int    line;       // token line (starts at 1)
	public int    col;        // token column (starts at 1)
	public String val;        // token value
	public int    numVal;     // numeric token value (for number and charCon)

	// --- error token
	public static final int none = 0;

	// --- token classes
	public static final int ident = 1, number = 2, charCon = 3;

	// --- operators and special characters
	public static final int
		plus = 4,      minus = 5,     times = 6,     slash = 7,     rem = 8,
		eql = 9,       neq = 10,      lss = 11,      leq = 12,      gtr = 13,
		geq = 14,      and = 15,      or = 16,       assign = 17,   pplus = 18,
		mminus = 19,   semicolon = 20, comma = 21,   period = 22,   lpar = 23,
		rpar = 24,     lbrack = 25,   rbrack = 26,   lbrace = 27,   rbrace = 28;

	// --- keywords
	public static final int
		break_ = 29,   class_ = 30,   else_ = 31,    final_ = 32,   if_ = 33,
		new_ = 34,     print_ = 35,   program_ = 36, read_ = 37,    return_ = 38,
		void_ = 39,    while_ = 40;

	// --- end of file token
	public static final int eof = 41;
}
