package MJ;

import java.io.*;
import java.nio.file.*;
import java.util.*;
import java.util.regex.*;

/* Mutation test for the compiler front end.
   It takes valid MicroJava programs, damages them at random (deleting, duplicating, replacing,
   inserting or swapping tokens) and checks that the scanner and parser always terminate and
   never throw an exception. It also reports how many errors a single damaged token causes.
   Usage: java MJ.Fuzz seed mutantsPerProgram program1.mj program2.mj ...
   Exit status: 0 = everything fine, 1 = an exception occurred, 2 = the parser did not terminate. */
public class Fuzz {
	static final String[] POOL = {";", ",", "(", ")", "{", "}", "[", "]", "=", "+", "-", "*", "/", "%", "==", "!=", "<", "<=",
		">", ">=", "&&", "||", ".", "++", "--", "if", "else", "while", "int", "char", "void", "return", "class", "final",
		"new", "print", "read", "break", "program", "x", "main", "1", "255", "'a'", "#", "!", "&", "|"};
	static final Pattern TOKEN = Pattern.compile(
		"'(\\\\.|[^'\\\\])'|[A-Za-z][A-Za-z0-9_]*|\\d+|==|!=|<=|>=|&&|\\|\\||\\+\\+|--|//[^\\n]*|\\S");

	// Splits a program into tokens (comments are dropped).
	public static List<String> tokens(String src) {
		List<String> result = new ArrayList<>();
		Matcher m = TOKEN.matcher(src);
		while (m.find()) {
			String t = m.group();
			if (!t.startsWith("//")) result.add(t);
		}
		return result;
	}

	// Joins tokens to a program text.
	public static String join(List<String> tokens) {
		StringBuilder sb = new StringBuilder();
		for (int i = 0; i < tokens.size(); i++) sb.append(tokens.get(i)).append(i % 9 == 8 ? "\n" : " ");
		return sb.toString();
	}

	// Damages the token list in one random way.
	static void mutate(List<String> ts, Random rnd) {
		if (ts.isEmpty()) return;
		int i = rnd.nextInt(ts.size());
		switch (rnd.nextInt(5)) {
			case 0: ts.remove(i); break;
			case 1: ts.add(i, ts.get(i)); break;
			case 2: ts.set(i, POOL[rnd.nextInt(POOL.length)]); break;
			case 3: ts.add(i, POOL[rnd.nextInt(POOL.length)]); break;
			default:
				if (i + 1 < ts.size()) {
					String a = ts.get(i);
					ts.set(i, ts.get(i + 1));
					ts.set(i + 1, a);
				}
		}
	}

	static volatile int result;
	static volatile Throwable thrown;

	public static void main(String[] args) throws Exception {
		PrintStream real = System.out;
		System.setOut(new PrintStream(new OutputStream() { public void write(int b) {} }));   // silence the compiler
		Random rnd = new Random(Long.parseLong(args[0]));
		int perProgram = Integer.parseInt(args[1]);
		int maxMutations = Integer.getInteger("maxmut", 3);
		long total = 0, crashes = 0, stillValid = 0;
		int[] histogram = new int[8];                     // number of errors after ONE damaged token
		long single = 0, sum = 0;
		for (int a = 2; a < args.length; a++) {
			List<String> original = tokens(new String(Files.readAllBytes(Paths.get(args[a]))));
			for (int k = 0; k < perProgram; k++) {
				int mutations = 1 + rnd.nextInt(maxMutations);
				List<String> ts = new ArrayList<>(original);
				for (int j = 0; j < mutations; j++) mutate(ts, rnd);
				final String text = join(ts);
				thrown = null;
				result = -1;
				Thread worker = new Thread(() -> {
					try {
						Scanner.init(new StringReader(text));
						Parser.parse();
						result = Scanner.errors + Parser.errors;
					} catch (Throwable e) {
						thrown = e;
					}
				});
				worker.setDaemon(true);
				worker.start();
				worker.join(5000);
				if (worker.isAlive()) {
					real.println("HANG on a damaged version of " + args[a] + ":\n" + text);
					System.exit(2);
				}
				total++;
				if (thrown != null) {
					crashes++;
					if (crashes <= 3) real.println("EXCEPTION " + thrown + " on a damaged version of " + args[a] + ":\n" + text);
					continue;
				}
				if (result == 0) stillValid++;
				if (mutations == 1) {
					single++;
					sum += result;
					histogram[Math.min(result, 7)]++;
				}
			}
		}
		real.println("damaged programs: " + total + "   hangs: 0   exceptions: " + crashes + "   still valid after damage: " + stillValid);
		real.print("one damaged token (" + single + " programs), number of reported errors: ");
		for (int i = 0; i < 8; i++) real.print((i == 7 ? ">=7" : "" + i) + ": " + histogram[i] + "   ");
		real.println();
		real.printf("average: %.2f errors per program%n", single == 0 ? 0.0 : (double) sum / single);
		if (crashes > 0) System.exit(1);
	}
}
