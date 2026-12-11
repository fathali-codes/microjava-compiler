/* Test driver for the symbol table: builds the table of a small program by hand. */

package MJ;

public class TestTab {
	public static void main(String[] args) {
		Tab.init();

		// program P
		Tab.insert(Obj.Prog, "P", Tab.noType);
		Tab.openScope();                                    // global scope

		// final int size = 10;
		Tab.insert(Obj.Con, "size", Tab.intType).val = 10;

		// class Table { int[] pos; int[] neg; }
		Struct intArr = new Struct(Struct.Arr, Tab.intType);
		Obj table = Tab.insert(Obj.Type, "Table", new Struct(Struct.Class));
		Tab.openScope();
		Tab.insert(Obj.Var, "pos", intArr);
		Tab.insert(Obj.Var, "neg", intArr);
		table.type.fields  = Tab.curScope.locals;
		table.type.nFields = Tab.curScope.nVars;
		Tab.closeScope();

		// Table val;
		Tab.insert(Obj.Var, "val", table.type);

		// void main() int x, i;
		Obj main = Tab.insert(Obj.Meth, "main", Tab.noType);
		Tab.openScope();
		Tab.insert(Obj.Var, "x", Tab.intType);
		Tab.insert(Obj.Var, "i", Tab.intType);
		main.locals = Tab.curScope.locals;
		main.nPars  = 0;
		Tab.dump();                                         // inside main: all three scopes
		Tab.closeScope();

		System.out.println("== lookups from the global scope");
		System.out.println("find(size)     -> kind " + Tab.find("size").kind + " (Con=0)");
		System.out.println("find(int)      -> kind " + Tab.find("int").kind + " (Type=2, from the universe)");
		System.out.println("find(len)      -> kind " + Tab.find("len").kind + " (Meth=3)");
		System.out.println("findField(pos) -> adr " + Tab.findField("pos", table.type).adr);
		System.out.println("findField(neg) -> adr " + Tab.findField("neg", table.type).adr);

		System.out.println("== errors");
		Tab.insert(Obj.Var, "val", Tab.intType);            // declared twice
		Tab.find("nothing");                                 // not found
		Tab.findField("zzz", table.type);                    // not a field
		System.out.println("errors counted: " + Parser.errors);

		System.out.println("== type rules");
		Struct intArr2  = new Struct(Struct.Arr, Tab.intType);
		Struct charArr  = new Struct(Struct.Arr, Tab.charType);
		Struct otherCls = new Struct(Struct.Class);
		Struct anyArr   = new Struct(Struct.Arr, Tab.noType);
		System.out.println("int[] equals int[]            " + intArr.equals(intArr2));
		System.out.println("int[] equals char[]           " + intArr.equals(charArr));
		System.out.println("int equals int                " + Tab.intType.equals(Tab.intType));
		System.out.println("int equals char               " + Tab.intType.equals(Tab.charType));
		System.out.println("Table equals other class      " + table.type.equals(otherCls));
		System.out.println("null assignable to Table      " + Tab.nullType.assignableTo(table.type));
		System.out.println("null assignable to int        " + Tab.nullType.assignableTo(Tab.intType));
		System.out.println("Table assignable to null      " + table.type.assignableTo(Tab.nullType));
		System.out.println("null compatible with int[]    " + Tab.nullType.compatibleWith(intArr));
		System.out.println("int[] compatible with null    " + intArr.compatibleWith(Tab.nullType));
		System.out.println("int compatible with null      " + Tab.intType.compatibleWith(Tab.nullType));
		System.out.println("int[] assignable to param a   " + intArr.assignableTo(anyArr));
		System.out.println("int assignable to param a     " + Tab.intType.assignableTo(anyArr));
	}
}
