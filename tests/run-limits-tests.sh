#!/usr/bin/env bash
# Compile and execute programs at the local variable and argument boundaries.
set -eo pipefail
cd "$(dirname "$0")/.."
javac MJ/*.java
mkdir -p out
dir=$(mktemp -d out/limits.XXXXXX)
trap 'rm -f "$dir/check.mj" "$dir/check.obj"; rmdir "$dir"' EXIT
check() {
    printf '%s\n' "$1" > "$dir/check.mj"
    java MJ.Compiler "$dir/check.mj" >/dev/null
    actual=$(java MJ.Run "$dir/check.obj" | tr -d '\r' | grep -v 'Completion took')
    if [[ "$actual" != "$2" ]]; then
        echo "FAIL expected $2, got $actual" >&2
        exit 1
    fi
}
vars=x1
pars="int x1"
args=1
for ((i=2; i<=128; i++)); do
    vars+=",x$i"
    pars+=",int x$i"
    args+=",$i"
    if [[ $i == 31 || $i == 128 ]]; then
        check "program Args { void f($pars) { print(x$i); } void main() { f($args); } }" "$i"
    fi
done
check "program Locals int[] a; { void main() int $vars; {
    x128 = 9; a = new int[1]; a[0]++; print(x128 + a[0]);
} }" 10
java MJ.Decode "$dir/check.obj" | grep -F 'enter 0, 130' >/dev/null
echo "program Excess { void main() int $vars,x129; {} }" > "$dir/check.mj"
if msg=$(java MJ.Compiler "$dir/check.mj") || [[ "$msg" != *"too many local variables"* ]]; then
    echo "FAIL expected rejection of 129 locals" >&2
    exit 1
fi
check 'program Nullable { void f(int[] a) { if (a == null) print(1); } void main() { f(null); } }' 1
echo "PASS     limits"
