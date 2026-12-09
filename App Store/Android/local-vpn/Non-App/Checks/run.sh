#!/usr/bin/env bash
set -euo pipefail
cd "$(dirname "$0")/../.."
OUT=$(mktemp -d)
trap 'rm -rf "$OUT"' EXIT
SOURCE=App/src/main/java/com/chads/localvpn
mapfile -d '' CHECK_FILES < <(find Non-App/Checks -name '*.java' -print0 | sort -z)
javac -d "$OUT" "$SOURCE/dns/DomainRules.java" "$SOURCE/dns/DnsMessage.java" \
    "$SOURCE/dns/Ipv4DnsPacket.java" "$SOURCE/forward/"*.java \
    "$SOURCE/vpn/lifecycle/"*.java "$SOURCE/core/concurrency/"*.java "$SOURCE/core/resources/"*.java "$SOURCE/data/VpnMode.java" \
    "$SOURCE/data/VpnConfiguration.java" "$SOURCE/data/SessionMetrics.java" \
    "$SOURCE/data/ActivityLog.java" "${CHECK_FILES[@]}"

case "${JAVA_ASSERTION_MODE:-both}" in
    both) ASSERTION_MODES=(-ea -da) ;;
    -ea|-da) ASSERTION_MODES=("$JAVA_ASSERTION_MODE") ;;
    *) echo 'JAVA_ASSERTION_MODE must be both, -ea or -da' >&2; exit 2 ;;
esac

for ASSERTIONS in "${ASSERTION_MODES[@]}"; do
    echo "JVM assertions: $ASSERTIONS"
    java "$ASSERTIONS" -cp "$OUT" checks.VerificationSuite "${1:-regression}"
done
