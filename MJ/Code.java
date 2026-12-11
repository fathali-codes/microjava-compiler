/* MicroJava Code Generator: Code
   ==============================
   The code buffer and the object file.
   Step A: instruction codes, emitting bytes, patching, writing the object file.
----------------------------------------------------------------------*/

package MJ;

import java.io.*;
import java.util.Arrays;

public class Code {
	public static final int  // instruction codes (they must agree with the VM, class Run)
		load = 1,      load0 = 2,     load1 = 3,     load2 = 4,     load3 = 5,
		store = 6,     store0 = 7,    store1 = 8,    store2 = 9,    store3 = 10,
		getstatic = 11, putstatic = 12, getfield = 13, putfield = 14, const0 = 15,
		const1 = 16,   const2 = 17,   const3 = 18,   const4 = 19,   const5 = 20,
		const_m1 = 21, const_ = 22,   add = 23,      sub = 24,      mul = 25,
		div = 26,      rem = 27,      neg = 28,      shl = 29,      shr = 30,
		new_ = 31,     newarray = 32, aload = 33,    astore = 34,   baload = 35,
		bastore = 36,  arraylength = 37, pop = 38,   jmp = 39,      jeq = 40,
		jne = 41,      jlt = 42,      jle = 43,      jgt = 44,      jge = 45,
		call = 46,     return_ = 47,  enter = 48,    exit = 49,     read = 50,
		print = 51,    bread = 52,    bprint = 53,   trap = 54;

	public static final int eq = 0, ne = 1, lt = 2, le = 3, gt = 4, ge = 5;   // compare operators
	public static int[] inverse = {ne, eq, ge, gt, le, lt};                   // inverse of each operator

	public static int pc;          // next free address in the code buffer
	public static int mainPc;      // address of the method main (set by the parser)
	public static int dataSize;    // size of the global data area in words (set by the parser)

	private static byte[] buf = new byte[3000];   // the code buffer (grows when needed)

	// Empties the code buffer before a new program is compiled.
	public static void init() {
		pc       = 0;
		mainPc   = -1;
		dataSize = 0;
	}

	// Appends 1 byte to the code buffer.
	public static void put(int x) {
		if (pc == buf.length) buf = Arrays.copyOf(buf, buf.length * 2);
		buf[pc++] = (byte) x;
	}

	// Appends 2 bytes (high byte first).
	public static void put2(int x) {
		put(x >> 8);
		put(x);
	}

	// Appends 4 bytes (high byte first).
	public static void put4(int x) {
		put2(x >> 16);
		put2(x);
	}

	// Patches 2 bytes at position pos (used to fill in jump addresses later).
	public static void put2(int pos, int x) {
		buf[pos]     = (byte) (x >> 8);
		buf[pos + 1] = (byte) x;
	}

	// Reads the 2 bytes at position pos.
	public static int get2(int pos) {
		return (buf[pos] << 8) + (buf[pos + 1] & 0xff);
	}

	// Returns a copy of the generated code.
	public static byte[] code() {
		return Arrays.copyOf(buf, pc);
	}

	// Writes the object file: "MJ", code size, size of the global data, address of main, code.
	public static void write(OutputStream s) throws IOException {
		DataOutputStream out = new DataOutputStream(s);
		out.writeByte('M');
		out.writeByte('J');
		out.writeInt(pc);
		out.writeInt(dataSize);
		out.writeInt(mainPc);
		out.write(buf, 0, pc);
		out.flush();
	}
}
