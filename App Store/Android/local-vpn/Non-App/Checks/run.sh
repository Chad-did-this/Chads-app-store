#!/usr/bin/env bash
set -euo pipefail
cd "$(dirname "$0")/../.."
OUT=$(mktemp -d)
trap 'rm -rf "$OUT"' EXIT
mapfile -d '' CHECK_FILES < <(find Non-App/Checks -name '*.java' -print0 | sort -z)
python3 Non-App/Checks/CheckSourceOrganization.py
HOST_SOURCES=(
    "App/features/activitylog/ActivityLog.java"
    "App/features/datausage/SessionMetrics.java"
    "App/features/dnsmanager/DnsForwardingPolicy.java"
    "App/features/dnsmanager/DnsMessage.java"
    "App/features/dnsmanager/DnsName.java"
    "App/features/dnsmanager/DnsQueryDeadline.java"
    "App/features/dnsmanager/DnsResponseValidator.java"
    "App/features/dnsmanager/DnsTransport.java"
    "App/features/dnsmanager/Ipv4DnsPacket.java"
    "App/features/dnsmanager/ResolverAddress.java"
    "App/features/domainblocking/DomainRules.java"
    "App/features/fulltraffic/DnsTcpSession.java"
    "App/features/fulltraffic/FailureReason.java"
    "App/features/fulltraffic/ForwardingPolicy.java"
    "App/features/fulltraffic/LocalSocksServer.java"
    "App/features/fulltraffic/NetworkDiagnostics.java"
    "App/features/fulltraffic/SocksAddress.java"
    "App/features/fulltraffic/SocksAuthenticator.java"
    "App/features/fulltraffic/SocksClientHandler.java"
    "App/features/fulltraffic/SocksConnectionAcceptor.java"
    "App/features/fulltraffic/SocksConnectionAdmission.java"
    "App/features/fulltraffic/SocksRequest.java"
    "App/features/fulltraffic/SocksRequestDispatcher.java"
    "App/features/fulltraffic/SocksUdpPacket.java"
    "App/features/fulltraffic/TcpFlowProgress.java"
    "App/features/fulltraffic/TcpRelay.java"
    "App/features/fulltraffic/UdpDestinationHistory.java"
    "App/features/fulltraffic/UdpIncomingPackets.java"
    "App/features/fulltraffic/UdpOutgoingPackets.java"
    "App/features/fulltraffic/UdpRelay.java"
    "App/features/fulltraffic/UdpReplyWriter.java"
    "App/features/ipblocking/IpBlockRules.java"
    "App/features/portblocking/PortBlockRules.java"
    "App/shared/concurrency/NetworkDeadlines.java"
    "App/shared/concurrency/WorkerTermination.java"
    "App/shared/configuration/NetworkLimits.java"
    "App/shared/configuration/PreferenceKeys.java"
    "App/shared/configuration/VpnConfiguration.java"
    "App/shared/configuration/VpnMode.java"
    "App/shared/lifecycle/LifecycleSnapshot.java"
    "App/shared/lifecycle/LifecycleState.java"
    "App/shared/lifecycle/ManagedSession.java"
    "App/shared/lifecycle/SessionLifecycle.java"
    "App/shared/lifecycle/SessionToken.java"
    "App/shared/lifecycle/VpnRuntimeStatus.java"
    "App/shared/resources/CleanupFailures.java"
    "App/shared/resources/OwnedResources.java"
    "App/shared/resources/SocketProtection.java"
    "App/shared/rules/DestinationRules.java"
)
javac -d "$OUT" "${HOST_SOURCES[@]}" "${CHECK_FILES[@]}"

case "${JAVA_ASSERTION_MODE:-both}" in
    both) ASSERTION_MODES=(-ea -da) ;;
    -ea|-da) ASSERTION_MODES=("$JAVA_ASSERTION_MODE") ;;
    *) echo 'JAVA_ASSERTION_MODE must be both, -ea or -da' >&2; exit 2 ;;
esac

for ASSERTIONS in "${ASSERTION_MODES[@]}"; do
    echo "JVM assertions: $ASSERTIONS"
    java "$ASSERTIONS" -cp "$OUT" checks.VerificationSuite "${1:-regression}"
done
