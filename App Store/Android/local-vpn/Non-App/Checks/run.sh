#!/usr/bin/env bash
set -eu
cd "$(dirname "$0")/../.."
OUT=$(mktemp -d)
trap 'rm -rf "$OUT"' EXIT
SRC=App/src/main/java/com/chads/localvpn/dns
javac -d "$OUT" "$SRC/DomainRules.java" "$SRC/DnsMessage.java" "$SRC/Ipv4DnsPacket.java" Non-App/Checks/LogicTest.java
java -ea -cp "$OUT" LogicTest
FWD=App/src/main/java/com/chads/localvpn/forward
javac -cp "$OUT" -d "$OUT" "$FWD"/*.java Non-App/Checks/ForwardingTest.java
java -ea -cp "$OUT" ForwardingTest
