#!/usr/bin/env bash
# Semantic tests: parse each tests/sem-*.mj and print the messages.
# For the declaration tests (sem-B-*) the symbol table is printed as well (-dump).
#   bash tests/run-semantic-tests.sh            compare with expected output
#   bash tests/run-semantic-tests.sh --update   (re)write expected output
cd "$(dirname "$0")/.." || exit 1
javac MJ/Token.java MJ/Scanner.java MJ/Parser.java MJ/Struct.java MJ/Obj.java MJ/Scope.java MJ/Tab.java MJ/Operand.java MJ/TestParser.java || exit 1
mkdir -p tests/expected

pass=0
fail=0
for f in tests/sem-*.mj; do
	name=$(basename "$f" .mj)
	opts=""
	case "$name" in sem-B-*) opts="-dump" ;; esac
	actual=$(java MJ.TestParser "$f" $opts | tr -d '\r')
	if [ "$1" = "--update" ]; then
		printf '%s\n' "$actual" > "tests/expected/$name.txt"
		echo "updated  $name"
		continue
	fi
	if [ ! -f "tests/expected/$name.txt" ]; then
		echo "MISSING  $name  (run with --update first)"
		fail=$((fail + 1))
		continue
	fi
	expected=$(tr -d '\r' < "tests/expected/$name.txt")
	if [ "$actual" = "$expected" ]; then
		echo "PASS     $name"
		pass=$((pass + 1))
	else
		echo "FAIL     $name"
		fail=$((fail + 1))
		diff <(echo "$expected") <(echo "$actual") | head -10
	fi
done

[ "$1" = "--update" ] || echo "passed: $pass, failed: $fail"
[ "$fail" -eq 0 ]
