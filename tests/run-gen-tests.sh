#!/usr/bin/env bash
# Code generation tests: compile each tests/gen-*.mj, then compare
#   (1) the decoded object code and (2) the output of the VM
# with the saved expected output. A file tests/gen-X.in, if present, is used as input.
#   bash tests/run-gen-tests.sh            compare
#   bash tests/run-gen-tests.sh --update   (re)write expected output (only after checking by hand!)
cd "$(dirname "$0")/.." || exit 1
javac -Xlint:-removal MJ/*.java || exit 1
mkdir -p tests/expected

pass=0
fail=0
for f in tests/gen-*.mj; do
	name=$(basename "$f" .mj)
	if ! msg=$(java MJ.Compiler "$f" 2>&1); then
		echo "FAIL     $name (does not compile)"
		echo "$msg" | head -5
		fail=$((fail + 1))
		continue
	fi
	in=/dev/null
	[ -f "tests/$name.in" ] && in="tests/$name.in"
	decoded=$(java MJ.Decode "tests/$name.obj" | tr -d '\r')
	ran=$(java MJ.Run "tests/$name.obj" < "$in" | tr -d '\r' | grep -v "Completion took")
	if [ "$1" = "--update" ]; then
		printf '%s\n' "$decoded" > "tests/expected/$name.decode.txt"
		printf '%s\n' "$ran"     > "tests/expected/$name.run.txt"
		echo "updated  $name"
		continue
	fi
	ok=1
	for kind in decode run; do
		if [ "$kind" = decode ]; then actual="$decoded"; else actual="$ran"; fi
		file="tests/expected/$name.$kind.txt"
		if [ ! -f "$file" ]; then echo "MISSING  $file  (run with --update first)"; ok=0; continue; fi
		expected=$(tr -d '\r' < "$file")
		if [ "$actual" != "$expected" ]; then
			echo "FAIL     $name $kind"
			diff <(echo "$expected") <(echo "$actual") | head -10
			ok=0
		fi
	done
	if [ "$ok" = 1 ]; then echo "PASS     $name"; pass=$((pass + 1)); else fail=$((fail + 1)); fi
done

[ "$1" = "--update" ] || echo "passed: $pass, failed: $fail"
[ "$fail" -eq 0 ]
