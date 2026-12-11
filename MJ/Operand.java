/* MicroJava Operand
   =================
   Describes an operand of an expression: its kind, type and location.
   (The Cond kind and its label fields are added later, with code generation.)
----------------------------------------------------------------------*/

package MJ;

public class Operand {
	public static final int  // operand kinds
		Con = 0, Local = 1, Static = 2, Stack = 3, Fld = 4, Elem = 5, Meth = 6, Cond = 7;

	public int    kind;     // Con, Local, Static, Stack, Fld, Elem, Meth, Cond
	public Struct type;     // operand type
	public int    val;      // Con: value
	public int    adr;      // Local, Static, Fld, Meth: address
	public Obj    obj;      // Meth: method object

	// Operand for a declared constant, variable or method.
	public Operand(Obj o) {
		type = o.type;
		switch (o.kind) {
			case Obj.Con:
				kind = Con;
				val  = o.val;
				break;
			case Obj.Var:
				kind = (o.level == 0) ? Static : Local;
				adr  = o.adr;
				break;
			case Obj.Meth:
				kind = Meth;
				obj  = o;
				adr  = o.adr;
				break;
			default:
				kind = Stack;                // not a value; the caller reports the error
				type = Tab.noType;
		}
	}

	// Operand for an int constant.
	public Operand(int val) {
		kind     = Con;
		type     = Tab.intType;
		this.val = val;
	}

	// Operand with explicit kind, value and type.
	public Operand(int kind, int val, Struct type) {
		this.kind = kind;
		this.val  = val;
		this.type = type;
	}
}
