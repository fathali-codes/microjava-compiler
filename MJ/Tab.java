/* MicroJava Symbol Table: Tab
   ===========================
   Opens and closes scopes, enters names and looks them up.
   Level convention: universe = -1, program (global) scope = 0, method scope = 1.
----------------------------------------------------------------------*/

package MJ;

public class Tab {
	private static final java.util.HashSet<String> reported = new java.util.HashSet<>();   // undeclared names already reported

	public static Scope curScope;     // current scope
	public static int   curLevel;     // nesting level of the current scope

	public static Struct intType, charType, nullType, noType;   // predeclared types
	public static Obj    chrObj, ordObj, lenObj, noObj;         // predeclared objects

	// Creates the universe scope with all predeclared names.
	public static void init() {
		reported.clear();
		curScope = null;
		curLevel = -2;                        // the first openScope() makes it -1
		noType   = new Struct(Struct.None);
		intType  = new Struct(Struct.Int);
		charType = new Struct(Struct.Char);
		nullType = new Struct(Struct.Class);
		noObj    = new Obj(Obj.Var, "noObj", noType);

		openScope();                          // universe
		insert(Obj.Type, "int",  intType);
		insert(Obj.Type, "char", charType);
		insert(Obj.Con,  "null", nullType);

		chrObj = insert(Obj.Meth, "chr", charType);     // chr(int i): char
		openScope();
		insert(Obj.Var, "i", intType);
		chrObj.nPars  = curScope.nVars;
		chrObj.locals = curScope.locals;
		closeScope();

		ordObj = insert(Obj.Meth, "ord", intType);      // ord(char ch): int
		openScope();
		insert(Obj.Var, "ch", charType);
		ordObj.nPars  = curScope.nVars;
		ordObj.locals = curScope.locals;
		closeScope();

		lenObj = insert(Obj.Meth, "len", intType);      // len(array a): int
		openScope();
		insert(Obj.Var, "a", new Struct(Struct.Arr, noType));
		lenObj.nPars  = curScope.nVars;
		lenObj.locals = curScope.locals;
		closeScope();
	}

	// Called at the start of every method: an undeclared name is reported once per method.
	public static void newMethod() {
		reported.clear();
	}

	// Opens a new scope nested in the current one.
	public static void openScope() {
		Scope s = new Scope();
		s.outer  = curScope;
		curScope = s;
		curLevel++;
	}

	// Closes the current scope (its objects stay reachable from their owners).
	public static void closeScope() {
		curScope = curScope.outer;
		curLevel--;
	}

	// Enters a new object into the current scope; reports an error if the name is taken.
	public static Obj insert(int kind, String name, Struct type) {
		Obj obj = new Obj(kind, name, type);
		if (name.equals("?")) return obj;                  // placeholder for a missing name: not entered
		if (kind == Obj.Var) {
			obj.adr   = curScope.nVars;
			obj.level = curLevel;
			curScope.nVars++;
		}
		Obj last = null;
		for (Obj p = curScope.locals; p != null; p = p.next) {
			if (p.name.equals(name)) Parser.semError(name + " declared twice");
			last = p;
		}
		if (last == null) curScope.locals = obj;   // keep declaration order
		else last.next = obj;
		return obj;
	}

	// Looks a name up like find, but returns null (and reports nothing) if there is no such name.
	public static Obj lookup(String name) {
		for (Scope s = curScope; s != null; s = s.outer)
			for (Obj p = s.locals; p != null; p = p.next)
				if (p.name.equals(name)) return p;
		return null;
	}

	// Looks a name up in the current scope and all outer scopes (innermost first).
	public static Obj find(String name) {
		Obj found = lookup(name);
		if (found != null) return found;
		if (name.equals("?")) return noObj;                // placeholder for a missing name: no message
		if (reported.add(name)) Parser.semError(name + " not found");   // once per method, to avoid follow-up errors
		return noObj;
	}

	// Looks a field up in a class type.
	public static Obj findField(String name, Struct type) {
		if (name.equals("?")) return noObj;                // placeholder for a missing name: no message
		for (Obj p = type.fields; p != null; p = p.next)
			if (p.name.equals(name)) return p;
		Parser.semError(name + " is not a field");
		return noObj;
	}

	// ---------- printing the table (for tests and debugging) ----------

	// Prints all open scopes, outermost first.
	public static void dump() {
		dumpScope(curScope);
	}

	private static int dumpScope(Scope s) {
		int level = (s.outer == null) ? -1 : dumpScope(s.outer) + 1;
		System.out.println("Scope level " + level + " (" + s.nVars + " vars)");
		for (Obj p = s.locals; p != null; p = p.next) dumpObj(p, "  ");
		return level;
	}

	private static void dumpObj(Obj o, String pad) {
		String[] kinds = {"Con", "Var", "Type", "Meth", "Prog"};
		StringBuilder sb = new StringBuilder();
		sb.append(pad).append(kinds[o.kind]).append(' ').append(o.name)
		  .append(" : ").append(typeText(o.type));
		switch (o.kind) {
			case Obj.Con:  sb.append(" = ").append(o.val); break;
			case Obj.Var:  sb.append(" adr=").append(o.adr).append(" level=").append(o.level); break;
			case Obj.Meth: sb.append(" nPars=").append(o.nPars); break;
		}
		System.out.println(sb);
		if (o.kind == Obj.Type && o.type.kind == Struct.Class)
			for (Obj f = o.type.fields; f != null; f = f.next) dumpObj(f, pad + "    ");
		if (o.kind == Obj.Meth)
			for (Obj l = o.locals; l != null; l = l.next) dumpObj(l, pad + "    ");
	}

	private static String typeText(Struct t) {
		if (t == noType)   return "none";
		if (t == nullType) return "null";
		switch (t.kind) {
			case Struct.Int:   return "int";
			case Struct.Char:  return "char";
			case Struct.Arr:   return typeText(t.elemType) + "[]";
			case Struct.Class: return "class(" + t.nFields + ")";
		}
		return "none";
	}
}
