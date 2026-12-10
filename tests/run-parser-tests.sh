#!/usr/bin/env bash
# Parser regression tests.
#   bash tests/run-parser-tests.sh            compare with expected output
#   bash tests/run-parser-tests.sh --update   (re)write expected output
cd "$(dirname "$0")/.." || exit 1
javac MJ/Token.java MJ/Scanner.java MJ/Parser.java MJ/TestParser.java || exit 1
mkdir -p tests/expected

pass=0
fail=0
for f in tests/parser-*.mj tests/sample.mj; do
	name=$(basename "$f" .mj)
	[ "$name" = sample ] && name=parser-sample    # keep apart from the scanner's sample.txt
	actual=$(java MJ.TestParser "$f" | tr -d '\r')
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
