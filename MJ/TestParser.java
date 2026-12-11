/* Test driver: parses a MicroJava source file and reports the number of errors.
   With a second argument "-dump" it also prints the symbol table. */

package MJ;

import java.io.*;

public class TestParser {
	public static void main(String[] args) throws IOException {
		Scanner.init(new BufferedReader(new FileReader(args[0])));
		Parser.parse();
		if (args.length > 1 && args[1].equals("-dump")) Tab.dump();
		int n = Scanner.errors + Parser.errors;
		System.out.println(n == 0 ? "OK: no errors" : n + " error(s)");
	}
}
