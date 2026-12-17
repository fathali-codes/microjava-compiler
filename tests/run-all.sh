#!/usr/bin/env bash
# Runs all test suites of the project and prints one line per suite.
#   bash tests/run-all.sh
cd "$(dirname "$0")/.." || exit 1
javac -Xlint:-removal MJ/*.java || exit 1
status=0
for suite in scanner parser tab semantic code gen limits; do
    if output=$(bash "tests/run-$suite-tests.sh" 2>&1); then
        printf "%-10s %s\n" "$suite" "$(tail -1 <<< "$output")"
    else
        printf "%s failed\n%s\n" "$suite" "$output" >&2
        status=1
    fi
done
[ "$status" -eq 0 ] && echo "ALL SUITES OK" || echo "SOME SUITE FAILED"
exit $status
