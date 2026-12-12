#!/usr/bin/env bash
set -euo pipefail
cd "$(dirname "$0")/../.."
OUT=$(mktemp -d)
trap 'rm -rf "$OUT"' EXIT
mapfile -d '' CHECK_FILES < <(find Non-App/Checks -name '*.java' -print0 | sort -z)
python3 Non-App/Checks/CheckSourceOrganization.py
HOST_SOURCES=(
    "App/features/fulltraffic/NativePacketEngineOwner.java"
    "App/features/activitylog/VpnActivityLog.java"
    "App/features/activitylog/ActivityLogEntry.java"
    "App/features/datausage/NetworkOutcome.java"
    "App/features/datausage/DnsPayloadDirection.java"
    "App/features/datausage/DnsTrafficObserver.java"
    "App/features/datausage/VpnStatisticsSnapshot.java"
    "App/features/datausage/VpnSessionStatistics.java"
    "App/features/dnsmanager/DnsForwardingPolicy.java"
    "App/features/dnsmanager/DnsRequestScheduler.java"
    "App/features/dnsmanager/DnsUdpResponseSizer.java"
    "App/features/dnsmanager/DnsQueryMessage.java"
    "App/features/dnsmanager/DnsWireFormatName.java"
    "App/features/dnsmanager/DnsQueryDeadline.java"
    "App/features/dnsmanager/DnsResponseValidator.java"
    "App/features/dnsmanager/UpstreamDnsTransport.java"
    "App/features/dnsmanager/Ipv4DnsPacket.java"
    "App/features/dnsmanager/Ipv4HeaderChecksum.java"
    "App/shared/vpn/VpnVirtualNetworkAddresses.java"
    "App/features/dnsmanager/DnsResolverAddressParser.java"
    "App/features/domainblocking/DomainBlockingRules.java"
    "App/features/fulltraffic/SocksDnsOverTcpSession.java"
    "App/features/fulltraffic/NetworkFailureReason.java"
    "App/features/fulltraffic/TrafficForwardingPolicy.java"
    "App/features/fulltraffic/LocalSocksServer.java"
    "App/features/fulltraffic/SocksProtocolReplyWriter.java"
    "App/features/fulltraffic/UdpDnsReplyHandler.java"
    "App/features/fulltraffic/NetworkDiagnostics.java"
    "App/features/fulltraffic/SocksEndpointAddress.java"
    "App/features/fulltraffic/SocksUsernamePasswordAuthenticator.java"
    "App/features/fulltraffic/SocksClientHandler.java"
    "App/features/fulltraffic/SocksConnectionAcceptor.java"
    "App/features/fulltraffic/SocksConnectionAdmission.java"
    "App/features/fulltraffic/SocksProxyRequest.java"
    "App/features/fulltraffic/SocksRequestDispatcher.java"
    "App/features/fulltraffic/SocksUdpPacket.java"
    "App/features/fulltraffic/TcpConnectionProgressMonitor.java"
    "App/features/fulltraffic/TcpRelay.java"
    "App/features/fulltraffic/UdpDestinationHistory.java"
    "App/features/fulltraffic/UdpIncomingPacketHandler.java"
    "App/features/fulltraffic/UdpOutgoingPacketHandler.java"
    "App/features/fulltraffic/UdpRelay.java"
    "App/features/fulltraffic/UdpReplyWriter.java"
    "App/features/ipblocking/IpAddressBlockingRules.java"
    "App/features/portblocking/PortBlockingRules.java"
    "App/shared/concurrency/SocketReadDeadline.java"
    "App/shared/concurrency/NetworkDeadlineScheduler.java"
    "App/shared/concurrency/WorkerShutdownManager.java"
    "App/shared/configuration/NetworkLimits.java"
    "App/shared/configuration/VpnSettingsPreferenceKeys.java"
    "App/shared/configuration/VpnConfiguration.java"
    "App/shared/configuration/VpnOperatingMode.java"
    "App/shared/lifecycle/VpnLifecycleStatusSnapshot.java"
    "App/shared/lifecycle/VpnLifecycleState.java"
    "App/shared/lifecycle/ManagedVpnSession.java"
    "App/shared/lifecycle/VpnSessionLifecycleManager.java"
    "App/shared/lifecycle/VpnLifecycleOperationWatchdog.java"
    "App/shared/lifecycle/VpnSessionNetworkCancellation.java"
    "App/shared/lifecycle/VpnSessionCancellationToken.java"
    "App/shared/lifecycle/VpnRuntimeStatus.java"
    "App/shared/resources/ResourceCleanupErrorCollector.java"
    "App/shared/resources/SessionResourceRegistry.java"
    "App/shared/resources/ResourceReleaseOperation.java"
    "App/shared/resources/AsyncResourceCleanup.java"
    "App/shared/resources/SocketProtection.java"
    "App/shared/rules/NumericIpAddressParser.java"
    "App/shared/rules/IpAndPortBlockingRuleEditor.java"
    "App/shared/rules/IpAndPortBlockingRules.java"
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
