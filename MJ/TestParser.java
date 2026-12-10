/* Test driver: parses a MicroJava source file and reports the number of errors. */

package MJ;

import java.io.*;

public class TestParser {
	public static void main(String[] args) throws IOException {
		Scanner.init(new BufferedReader(new FileReader(args[0])));
		Parser.parse();
		int n = Scanner.errors + Parser.errors;
		System.out.println(n == 0 ? "OK: no errors" : n + " error(s)");
	}
}
