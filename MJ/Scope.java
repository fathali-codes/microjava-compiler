/* MicroJava Symbol Table: Scope
   =============================
   Head node of one scope; the objects declared in it hang from locals.
----------------------------------------------------------------------*/

package MJ;

public class Scope {
	public Scope outer;    // next outer scope
	public Obj   locals;   // objects declared in this scope
	public int   nVars;    // number of variables declared in this scope
}
