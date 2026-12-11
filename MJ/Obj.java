/* MicroJava Symbol Table: Obj
   ===========================
   Describes one declared name (constant, variable, type, method, program).
----------------------------------------------------------------------*/

package MJ;

public class Obj {
	public static final int Con = 0, Var = 1, Type = 2, Meth = 3, Prog = 4;  // object kinds

	public int    kind;     // Con, Var, Type, Meth, Prog
	public String name;     // object name
	public Struct type;     // object type
	public Obj    next;     // next object in this scope
	public int    val;      // Con: constant value
	public int    adr;      // Var, Meth: address
	public int    level;    // Var: declaration level (0 = global, 1 = local)
	public int    nPars;    // Meth: number of parameters
	public Obj    locals;   // Meth: parameters and local variables

	public Obj(int kind, String name, Struct type) {
		this.kind = kind;
		this.name = name;
		this.type = type;
	}
}
