#!/usr/bin/env bash
set -euo pipefail
cd "$(dirname "$0")/.."
OUT="$(mktemp -d)"
trap 'rm -rf "$OUT"' EXIT
BASE=app/src/main/java/com/sett/sandboxserver
java tests/Compile.java -source 17 -target 17 -d "$OUT" "$BASE/Store.java" "$BASE/PublicApi.java" tests/PolicyTest.java
java -cp "$OUT" com.sett.sandboxserver.PolicyTest
