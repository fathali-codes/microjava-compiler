#!/usr/bin/env bash
# Mutation test of the front end: damages valid programs at random and checks that the compiler
# always terminates and never throws an exception; then deletes every token of the valid programs
# one at a time and shows how many errors are reported. Takes a few seconds.
#   bash tests/run-fuzz.sh
set -eo pipefail
cd "$(dirname "$0")/.." || exit 1
# One output directory works on Windows and Unix.
mkdir -p tests/fuzz/classes
javac -Xlint:-removal -d tests/fuzz/classes MJ/*.java tests/fuzz/MJ/*.java

programs="tests/gen-*.mj tests/sem-C-ok.mj tests/sem-B-ok.mj tests/parser-A-ok.mj tests/parser-B-ok.mj tests/parser-C-ok.mj tests/sample.mj"
echo "== random damage, 1 to 3 changed tokens"
java -cp tests/fuzz/classes MJ.Fuzz 12345 150 $programs || { echo "FAIL     fuzz"; exit 1; }
echo
echo "== random damage, 1 to 8 changed tokens"
java -Dmaxmut=8 -cp tests/fuzz/classes MJ.Fuzz 777 100 $programs || { echo "FAIL     fuzz"; exit 1; }
echo
echo "== every single token deleted, one at a time"
java -cp tests/fuzz/classes MJ.Fuzz2 $programs
echo
echo "PASS     fuzz (no hang, no exception)"
