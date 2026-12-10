/* MicroJava Symbol Table: Struct
   ==============================
   Describes the structure of a type (int, char, array, class).
----------------------------------------------------------------------*/

package MJ;

public class Struct {
	public static final int None = 0, Int = 1, Char = 2, Arr = 3, Class = 4;  // structure kinds

	public int    kind;        // None, Int, Char, Arr, Class
	public Struct elemType;    // for Arr: element type
	public int    nFields;     // for Class: number of fields
	public Obj    fields;      // for Class: list of fields

	public Struct(int kind) {
		this.kind = kind;
	}

	public Struct(int kind, Struct elemType) {
		this.kind     = kind;
		this.elemType = elemType;
	}

	// True for arrays and classes (types whose values are references).
	public boolean isRefType() {
		return kind == Arr || kind == Class;
	}

	// True if this and other are the same type:
	// arrays are the same if their element types are the same,
	// all other types are the same only if they are the same node.
	public boolean equals(Struct other) {
		if (kind == Arr) return other.kind == Arr && elemType.equals(other.elemType);
		return this == other;
	}

	// True if this and other may be compared (same type, or a reference type and null).
	public boolean compatibleWith(Struct other) {
		return this.equals(other)
		    || (this == Tab.nullType && other.isRefType())
		    || (other == Tab.nullType && this.isRefType());
	}

	// True if a value of this type may be assigned to a variable of type dest.
	// The last case lets any array be passed to len(), whose parameter is an array of noType.
	public boolean assignableTo(Struct dest) {
		return this.equals(dest)
		    || (this == Tab.nullType && dest.isRefType())
		    || (this.kind == Arr && dest.kind == Arr && dest.elemType == Tab.noType);
	}
}
