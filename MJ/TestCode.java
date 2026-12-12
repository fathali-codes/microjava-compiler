/* Test driver for the code buffer: assembles a small program by hand and writes an object file.
   Usage: java MJ.TestCode out.obj */

package MJ;

import java.io.*;

public class TestCode {
	public static void main(String[] args) throws IOException {
		Code.init();
		Code.dataSize = 1;                                        // one global variable
		Code.mainPc   = Code.pc;

		Code.put(Code.enter); Code.put(0); Code.put(1);           // enter 0, 1: one local variable

		// local0 = 3 + 4 * 5;  print(local0, 4);  newline
		Code.put(Code.const3); Code.put(Code.const4); Code.put(Code.const5);
		Code.put(Code.mul);    Code.put(Code.add);    Code.put(Code.store0);
		Code.put(Code.load0);  Code.put(Code.const4); Code.put(Code.print);
		Code.put(Code.const_); Code.put4(10); Code.put(Code.const1); Code.put(Code.bprint);

		// global0 = 1000 - 2;  print(global0, 0);  newline
		Code.put(Code.const_);    Code.put4(1000); Code.put(Code.const2); Code.put(Code.sub);
		Code.put(Code.putstatic); Code.put2(0);
		Code.put(Code.getstatic); Code.put2(0);    Code.put(Code.const0); Code.put(Code.print);
		Code.put(Code.const_); Code.put4(10); Code.put(Code.const1); Code.put(Code.bprint);

		// local0 = 0;  while (local0 < 3) { print(local0, 0); local0++; }
		Code.put(Code.const0); Code.put(Code.store0);
		int top = Code.pc;                                        // loop start
		Code.put(Code.load0);  Code.put(Code.const3);
		Code.put(Code.jge);    Code.put2(0);                      // jump out of the loop (patched below)
		int patch = Code.pc - 2;
		Code.put(Code.load0);  Code.put(Code.const0); Code.put(Code.print);
		Code.put(Code.load0);  Code.put(Code.const1); Code.put(Code.add); Code.put(Code.store0);
		Code.put(Code.jmp);    Code.put2(top);                    // jump back
		Code.put2(patch, Code.pc);                                // the loop exit is here

		Code.put(Code.exit);
		Code.put(Code.return_);

		Code.write(new FileOutputStream(args[0]));
	}
}
