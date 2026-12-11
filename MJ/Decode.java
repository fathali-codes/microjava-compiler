/* Stand-alone program: decodes a MicroJava object file.
   Usage: java MJ.Decode fileName.obj */

package MJ;

import java.io.*;

public class Decode {
	public static void main(String[] args) throws IOException {
		DataInputStream in = new DataInputStream(new FileInputStream(args[0]));
		byte[] sig = new byte[2];
		in.readFully(sig);
		if (sig[0] != 'M' || sig[1] != 'J') {
			System.out.println("-- not a MicroJava object file");
			return;
		}
		int codeSize = in.readInt();
		int dataSize = in.readInt();
		int mainPc   = in.readInt();
		byte[] code = new byte[codeSize];
		in.readFully(code);
		System.out.println("codeSize=" + codeSize + " dataSize=" + dataSize + " mainPc=" + mainPc);
		Decoder.decode(code, 0, codeSize);
	}
}
