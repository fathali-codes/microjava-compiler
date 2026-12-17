/* MicroJava Decoder
   =================
   Prints generated code in readable form (used to check the code generator).
----------------------------------------------------------------------*/

package MJ;

public class Decoder {
	private static final String[] names = {
		"???", "load", "load0", "load1", "load2", "load3",
		"store", "store0", "store1", "store2", "store3",
		"getstatic", "putstatic", "getfield", "putfield",
		"const0", "const1", "const2", "const3", "const4", "const5", "const_m1", "const",
		"add", "sub", "mul", "div", "rem", "neg", "shl", "shr",
		"new", "newarray", "aload", "astore", "baload", "bastore", "arraylength", "pop",
		"jmp", "jeq", "jne", "jlt", "jle", "jgt", "jge",
		"call", "return", "enter", "exit", "read", "print", "bread", "bprint", "trap"
	};

	private static byte[] code;
	private static int    cur;

	private static int next()  { return code[cur++] & 0xff; }
	private static int next2() { return (short) ((next() << 8) + (next() & 0xff)); }
	private static int next4() { return (next2() << 16) + (next2() & 0xffff); }

	// Prints the instructions in code[beg .. end-1], one per line: "address: name operands".
	public static void decode(byte[] bytes, int beg, int end) {
		code = bytes;
		cur  = beg;
		while (cur < end) {
			int adr = cur;
			int op  = next();
			StringBuilder sb = new StringBuilder();
			sb.append(String.format("%4d: ", adr));
			if (op < 1 || op >= names.length) {
				sb.append("??? (").append(op).append(')');
			} else {
				sb.append(names[op]);
				switch (op) {
					case Code.load: case Code.store: case Code.newarray: case Code.trap:
						sb.append(' ').append(next());
						break;
					case Code.getstatic: case Code.putstatic: case Code.getfield: case Code.putfield:
					case Code.new_: case Code.call:
					case Code.jmp: case Code.jeq: case Code.jne: case Code.jlt:
					case Code.jle: case Code.jgt: case Code.jge:
						sb.append(' ').append(next2());
						break;
					case Code.const_:
						sb.append(' ').append(next4());
						break;
					case Code.enter:
						int pars = next();
						int vars = next();
						sb.append(' ').append(pars).append(", ").append(vars);
						break;
				}
			}
			System.out.println(sb);
		}
	}
}
