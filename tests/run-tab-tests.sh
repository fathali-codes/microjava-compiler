#!/usr/bin/env bash
# Symbol table test: compares the output of TestTab with the saved expected output.
#   bash tests/run-tab-tests.sh            compare
#   bash tests/run-tab-tests.sh --update   (re)write expected output
cd "$(dirname "$0")/.." || exit 1
javac MJ/Token.java MJ/Scanner.java MJ/Parser.java MJ/Struct.java MJ/Obj.java MJ/Scope.java MJ/Tab.java MJ/TestTab.java || exit 1
mkdir -p tests/expected

actual=$(java MJ.TestTab | tr -d '\r')
if [ "$1" = "--update" ]; then
	printf '%s\n' "$actual" > tests/expected/tab.txt
	echo "updated  tab"
	exit 0
fi
if [ ! -f tests/expected/tab.txt ]; then
	echo "MISSING  tab  (run with --update first)"
	exit 1
fi
expected=$(tr -d '\r' < tests/expected/tab.txt)
if [ "$actual" = "$expected" ]; then
	echo "PASS     tab"
else
	echo "FAIL     tab"
	diff <(echo "$expected") <(echo "$actual") | head -10
	exit 1
fi
