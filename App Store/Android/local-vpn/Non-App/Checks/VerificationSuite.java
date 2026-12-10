package checks;

import checks.dns.DomainRuleChecks;
import checks.dns.DnsMessageChecks;
import checks.dns.Ipv4DnsPacketChecks;
import checks.dns.DnsPolicyChecks;
import checks.dns.DnsUpstreamChecks;
import checks.dns.DnsRepairChecks;
import checks.policy.DestinationRuleChecks;
import checks.proxy.ProxyAdmissionBaseline;
import checks.proxy.ProxyAuthenticationChecks;
import checks.proxy.ProxyDiagnosticChecks;
import checks.proxy.NetworkDiagnosticChecks;
import checks.lifecycle.LifecycleChecks;
import checks.lifecycle.ObservationChecks;
import checks.lifecycle.WorkerTerminationChecks;
import checks.tcp.TcpForwardingChecks;
import checks.tcp.TcpProgressChecks;
import checks.udp.UdpForwardingChecks;
import checks.udp.UdpRepairChecks;
import checks.udp.UdpNetworkChecks;
import checks.lifecycle.ConnectionOwnershipChecks;
import java.net.BindException;

public final class VerificationSuite {
    private int passed;
    private int failed;
    private int blocked;

    @FunctionalInterface
    private interface Scenario {
        void run() throws Exception;
    }

    private void check(String name, Scenario scenario) {
        try {
            scenario.run();
            passed++;
            System.out.println("PASS " + name);
        } catch (BindException unavailable) {
            blocked++;
            System.out.println("BLOCKED " + name + ": controlled loopback fixture cannot bind: " + unavailable);
        } catch (Exception | AssertionError failure) {
            failed++;
            System.out.println("FAIL " + name + ": " + failure);
        }
    }

    private void regression() {
        check("DNS domain matching", DomainRuleChecks::domainMatching);
        check("DNS message parsing", DnsMessageChecks::messageParsing);
        check("IPv4 DNS packet round trip", Ipv4DnsPacketChecks::ipv4PacketRoundTrip);
        check("DNS policy denial", DnsPolicyChecks::domainDenial);
        check("Destination rules", DestinationRuleChecks::exactDestinationRules);
        check("Proxy password rejection", ProxyAuthenticationChecks::passwordRejection);
        check("Proxy destination denial", ProxyAuthenticationChecks::destinationDenial);
        check("TCP payload and half-close", TcpForwardingChecks::payloadAndHalfClose);
        check("UDP payload round trip", UdpForwardingChecks::payloadRoundTrip);
        check("Authentication failure diagnostic", ProxyDiagnosticChecks::rejectedPasswordReason);
        check("Admission saturation diagnostic", ProxyDiagnosticChecks::admissionReason);
        check("Socket protection failure diagnostic", ProxyDiagnosticChecks::protectionFailureReason);
        check("Repeated failure log bound", NetworkDiagnosticChecks::boundedRepeatedEvents);
        check("Diagnostic callback isolation", NetworkDiagnosticChecks::failedLogCallback);
        check("Duplicate/canceled start", LifecycleChecks::duplicateAndCanceledStart);
        check("Startup rollback and retained failure", LifecycleChecks::startupRollbackAndFailureRetention);
        check("Cleanup residue blocks restart", LifecycleChecks::cleanupResidueBlocksRestart);
        check("Late old-session completion", LifecycleChecks::staleCompletionCannotFailNewSession);
        check("Revoke during startup", LifecycleChecks::revokeDuringBlockedStartup);
        check("Generation metrics and independent clear", ObservationChecks::retiredMetricsAndIndependentLogClear);
        check("Dated bounded session log", ObservationChecks::boundedDatedSessionLog);
        check("Immutable configuration and mode", ObservationChecks::immutableConfigAndUnknownMode);
        check("Independent resource cleanup", ObservationChecks::independentCleanup);
        check("Process-wide resource lease", LifecycleChecks::processResourceLease);
        check("Health failure and bounded poll", LifecycleChecks::healthFailureAndBoundedPoll);
        check("Stale service status rejected", ObservationChecks::staleServiceStatusRejected);
        check("Uncooperative pool termination", WorkerTerminationChecks::uncooperativePool);
        check("Uncooperative reader termination", WorkerTerminationChecks::uncooperativeThread);
        check("DNS root question", DnsMessageChecks::rootQuestionRequirement);
        check("DNS name bounds and escaped labels", DnsRepairChecks::nameBoundsAndBinaryLabels);
        check("DNS response correlation and structure", DnsRepairChecks::responseCorrelationAndStructure);
        check("Shared DNS transport parity", DnsRepairChecks::sharedResolverParity);
        check("DNS UDP truncation retries TCP", DnsRepairChecks::tcpRetryUsesSameQuery);
        check("DNS malformed TCP retry rejected", DnsRepairChecks::malformedTcpRetryRejected);
        check("DNS absolute slow-stream deadline", DnsRepairChecks::slowTcpCannotResetDeadline);
        check("DNS stop cancels outstanding query", DnsRepairChecks::closeCancelsOutstandingQuery);
        check("SOCKS actual upstream bound endpoint", TcpForwardingChecks::boundEndpointRequirement);
        check("Owned resource failure and retry", ConnectionOwnershipChecks::failedCloseRetainedAndRetried);
        check("Stop closes blocked upstream TCP", ConnectionOwnershipChecks::stopClosesBlockedTcp);
        check("Stop during upstream acquisition", ConnectionOwnershipChecks::stopDuringSocketAcquisition);
        check("UDP frame bounds and fragmentation", UdpRepairChecks::codecBoundsAndFragmentation);
        check("UDP inbound lifetime and bounded history", UdpRepairChecks::inboundActivityRefreshesLifetime);
        check("UDP oversized reply not counted", UdpRepairChecks::oversizedReplyNotCounted);
        check("UDP fatal receive terminates", UdpRepairChecks::fatalReadTerminatesWithoutSpin);
        check("UDP invalid client and fragment isolation", UdpNetworkChecks::rejectsBadClientAndContinues);
        check("UDP unexpected upstream rejected", UdpNetworkChecks::rejectsUnexpectedUpstream);
        check("UDP protection failure reply and cleanup", UdpNetworkChecks::protectionFailureRepliesAndCloses);
        check("UDP stop closes association sockets", UdpNetworkChecks::stopClosesAssociationSockets);
        check("TCP one-way progress survives quiet reverse", TcpProgressChecks::oneWayProgressSurvivesQuietReverse);
        check("TCP idle flow closes both sockets", TcpProgressChecks::idleFlowClosesBothSockets);
        check("TCP blocked write is canceled", TcpProgressChecks::blockedWriteIsCanceled);
        check("DNS large TCP response preserved", DnsRepairChecks::largeTcpResponsePreserved);
        check("DNS persistent large TCP framing", DnsRepairChecks::persistentLargeTcpRequests);
    }

    private void baseline() throws Exception {
        check("D02 controlled upstream DNS response", DnsUpstreamChecks::controlledResponse);
        check("D04 root-name question requirement", DnsMessageChecks::rootQuestionRequirement);
        check("D04 mismatched DNS question rejection", DnsUpstreamChecks::rejectMismatchedQuestion);
        check("T03 real CONNECT bound endpoint requirement", TcpForwardingChecks::boundEndpointRequirement);
        ProxyAdmissionBaseline.observeSeventeenthSession();
    }

    public static void main(String[] arguments) throws Exception {
        VerificationSuite suite = new VerificationSuite();
        String mode = arguments.length == 0 ? "regression" : arguments[0];

        if (mode.equals("regression")) {
            suite.regression();
        } else if (mode.equals("baseline")) {
            suite.baseline();
        } else {
            throw new IllegalArgumentException("Expected regression or baseline");
        }

        System.out.println("RESULT " + mode + ": passed=" + suite.passed
            + ", failed=" + suite.failed + ", blocked=" + suite.blocked);
        if (suite.failed != 0 || suite.blocked != 0) {
            System.exit(1);
        }
    }
}
