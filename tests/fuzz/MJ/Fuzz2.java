package MJ;

import java.io.*;
import java.nio.file.*;
import java.util.*;

/* Exhaustive test: deletes every single token of the given valid programs, one at a time,
   and counts how many errors the compiler reports for each kind of deleted token.
   Usage: java MJ.Fuzz2 program1.mj program2.mj ... */
public class Fuzz2 {
	static final Set<String> KEYWORDS = Set.of("int", "char", "void", "if", "else", "while", "return", "class", "final",
		"new", "print", "read", "break", "program");

	public static void main(String[] args) throws Exception {
		PrintStream real = System.out;
		System.setOut(new PrintStream(new OutputStream() { public void write(int b) {} }));
		Map<String, int[]> stats = new TreeMap<>();
		int[] all = new int[6];
		for (String file : args) {
			List<String> original = Fuzz.tokens(new String(Files.readAllBytes(Paths.get(file))));
			for (int i = 0; i < original.size(); i++) {
				List<String> ts = new ArrayList<>(original);
				String token = ts.remove(i);
				String kind = token.matches("[A-Za-z][A-Za-z0-9_]*") ? (KEYWORDS.contains(token) ? token : "(name)")
				            : token.matches("\\d+") ? "(number)" : token.startsWith("'") ? "(char)" : token;
				Scanner.init(new StringReader(Fuzz.join(ts)));
				Parser.parse();
				int bucket = Math.min(Scanner.errors + Parser.errors, 5);
				stats.computeIfAbsent(kind, k -> new int[6])[bucket]++;
				all[bucket]++;
			}
		}
		real.println("deleted token      programs   0 err   1 err   2 err   3 err   4 err  >=5 err   exactly one error");
		for (Map.Entry<String, int[]> e : stats.entrySet()) {
			int[] h = e.getValue();
			int sum = 0;
			for (int x : h) sum += x;
			if (sum >= 40) real.printf("%-16s %9d %7d %7d %7d %7d %7d %8d   %5.1f%%%n", e.getKey(), sum, h[0], h[1], h[2], h[3], h[4], h[5], 100.0 * h[1] / sum);
		}
		int sum = 0;
		for (int x : all) sum += x;
		real.printf("%-16s %9d %7d %7d %7d %7d %7d %8d   %5.1f%%%n", "ALL TOKENS", sum, all[0], all[1], all[2], all[3], all[4], all[5], 100.0 * all[1] / sum);
	}
}
