#!/usr/bin/env bash
# Code buffer test: TestCode assembles a program by hand; we compare the decoded code
# and the output of the VM with the saved expected output.
#   bash tests/run-code-tests.sh            compare
#   bash tests/run-code-tests.sh --update   (re)write expected output
cd "$(dirname "$0")/.." || exit 1
javac -Xlint:-removal MJ/Code.java MJ/Decoder.java MJ/Decode.java MJ/TestCode.java MJ/Run.java || exit 1
mkdir -p tests/expected

java MJ.TestCode tests/out-code-A.obj || exit 1
decoded=$(java MJ.Decode tests/out-code-A.obj | tr -d '\r')
ran=$(java MJ.Run tests/out-code-A.obj | tr -d '\r' | grep -v "Completion took")

if [ "$1" = "--update" ]; then
	printf '%s\n' "$decoded" > tests/expected/code-A.decode.txt
	printf '%s\n' "$ran"     > tests/expected/code-A.run.txt
	echo "updated  code-A"
	exit 0
fi

fail=0
for kind in decode run; do
	if [ "$kind" = decode ]; then actual="$decoded"; else actual="$ran"; fi
	file="tests/expected/code-A.$kind.txt"
	if [ ! -f "$file" ]; then echo "MISSING  $file  (run with --update first)"; fail=1; continue; fi
	expected=$(tr -d '\r' < "$file")
	if [ "$actual" = "$expected" ]; then
		echo "PASS     code-A $kind"
	else
		echo "FAIL     code-A $kind"
		diff <(echo "$expected") <(echo "$actual") | head -10
		fail=1
	fi
done
exit $fail
