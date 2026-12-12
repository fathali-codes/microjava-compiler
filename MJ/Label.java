/* MicroJava Code Generator: Label
   ===============================
   A jump target. Jumps to a label that is not known yet are remembered
   and get their address when the label is placed with here().
----------------------------------------------------------------------*/

package MJ;

import java.util.ArrayList;

public class Label {
	private int adr = -1;                                            // address of the label; -1 while unknown
	private final ArrayList<Integer> patches = new ArrayList<>();    // jump operands waiting for the address

	// Writes the address of this label as the operand of a jump instruction,
	// or reserves the 2 bytes if the address is not known yet.
	public void putAdr() {
		if (adr >= 0) {
			Code.put2(adr);
		} else {
			patches.add(Code.pc);
			Code.put2(0);
		}
	}

	// This label is at the current code position: all waiting jumps get its address.
	public void here() {
		for (int pos : patches) Code.put2(pos, Code.pc);
		patches.clear();
		adr = Code.pc;
	}

	// All jumps that wait for other now wait for this label instead.
	public void merge(Label other) {
		if (adr >= 0) {
			for (int pos : other.patches) Code.put2(pos, adr);
		} else {
			patches.addAll(other.patches);
		}
		other.patches.clear();
	}
}
