#!/usr/bin/env bash
set -euo pipefail
cd "$(dirname "$0")/.."
OUT="$(mktemp -d)"
trap 'rm -rf "$OUT"' EXIT
BASE=app/src/main/java/com/sett/sandboxserver
java tests/Compile.java -source 17 -target 17 -d "$OUT" "$BASE/Store.java" "$BASE/PublicApi.java" "$BASE/RequestLog.java" "$BASE/TunnelDiagnostics.java" tests/PolicyTest.java tests/RequestLogTest.java tests/TunnelDiagnosticsTest.java
java -cp "$OUT" com.sett.sandboxserver.PolicyTest
java -cp "$OUT" com.sett.sandboxserver.RequestLogTest

java -cp "$OUT" com.sett.sandboxserver.TunnelDiagnosticsTest
