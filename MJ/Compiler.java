/* MicroJava Compiler: main program
   ================================
   Usage: java MJ.Compiler fileName.mj [-decode]
   Reads fileName.mj and writes the object file fileName.obj.
----------------------------------------------------------------------*/

package MJ;

import java.io.*;

public class Compiler {
	public static void main(String[] args) {
		String inName  = null;
		boolean decode = false;
		for (String a : args) {
			if (a.equals("-decode")) decode = true;
			else inName = a;
		}
		if (inName == null) {
			System.out.println("Syntax: java MJ.Compiler fileName.mj [-decode]");
			return;
		}
		String outName = inName.endsWith(".mj") ? inName.substring(0, inName.length() - 3) + ".obj"
		                                         : inName + ".obj";
		try {
			Scanner.init(new BufferedReader(new FileReader(inName)));
		} catch (FileNotFoundException e) {
			System.out.println("-- file " + inName + " not found");
			System.exit(1);
		}
		Parser.parse();
		if (Parser.errors == 0 && Parser.unsupported > 0) {
			System.out.println("-- code generation for if, while and method calls is not implemented yet");
			Parser.errors++;
		}
		if (Parser.errors == 0 && Code.pc > 32767) {
			System.out.println("-- program too large (more than 32767 bytes of code)");
			Parser.errors++;
		}
		int n = Scanner.errors + Parser.errors;
		if (n > 0) {
			System.out.println(n + " error(s), no object file written");
			System.exit(1);
		}
		try {
			OutputStream out = new FileOutputStream(outName);
			Code.write(out);
			out.close();
		} catch (IOException e) {
			System.out.println("-- cannot write " + outName);
			System.exit(1);
		}
		System.out.println("compiled " + inName + " -> " + outName + " (" + Code.pc + " bytes of code)");
		if (decode) Decoder.decode(Code.code(), 0, Code.pc);
	}
}
