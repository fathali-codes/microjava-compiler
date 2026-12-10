/* Test driver: prints all tokens of a MicroJava source file. */

package MJ;

import java.io.*;

public class TestScanner {
	private static final String[] names = {
		"none", "ident", "number", "charCon",
		"plus", "minus", "times", "slash", "rem",
		"eql", "neq", "lss", "leq", "gtr", "geq", "and", "or", "assign", "pplus", "mminus",
		"semicolon", "comma", "period", "lpar", "rpar", "lbrack", "rbrack", "lbrace", "rbrace",
		"break_", "class_", "else_", "final_", "if_", "new_", "print_", "program_", "read_",
		"return_", "void_", "while_", "eof"
	};

	public static void main(String[] args) throws IOException {
		Scanner.init(new BufferedReader(new FileReader(args[0])));
		Token t;
		do {
			t = Scanner.next();
			System.out.print(t.line + ":" + t.col + "  " + names[t.kind]);
			if (t.val != null) System.out.print("  \"" + t.val + "\"");
			if (t.kind == Token.number || t.kind == Token.charCon) System.out.print("  numVal=" + t.numVal);
			System.out.println();
		} while (t.kind != Token.eof);
	}
}
