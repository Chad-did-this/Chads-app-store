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
import checks.lifecycle.NativeDependentCleanupChecks;
import com.chads.localvpn.forward.ClientReleaseOwnershipChecks;
import checks.lifecycle.BlockedResourceCleanupChecks;
import checks.lifecycle.IndependentCancellationChecks;
import checks.lifecycle.LifecycleFailureProbes;
import checks.lifecycle.LifecycleDeadlineChecks;
import checks.lifecycle.ResourceAcquisitionChecks;
import checks.lifecycle.CategoryTwoLifecycleChecks;
import checks.lifecycle.ServiceAttachmentChecks;
import checks.lifecycle.NativeEngineOwnershipChecks;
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
        check("VPN consent cancellation and recreation", checks.control.VpnConsentRequestChecks::consentCancellationAndRecreation);
        check("TCP and UDP DNS client write accounting", checks.dns.DnsClientDeliveryChecks::udpAndTcpRepliesCountAfterSuccessfulWrites);
        check("UDP source, malformed and policy drop outcomes", checks.udp.UdpDiscardOutcomeChecks::rejectedDatagramsCountOnceAndValidTrafficContinues);
        check("IP, port and invalid destination outcomes", checks.policy.ForwardingOutcomeChecks::ipPortAndInvalidRequestHaveDistinctOutcomes);
        check("Effective DNS resolver obeys IP and port rules", checks.policy.ForwardingOutcomeChecks::effectiveResolverCannotBypassIpOrPortRules);
        check("Local DNS and allowed upstream controls", checks.policy.ForwardingOutcomeChecks::localDomainReplyNeedsNoAllowedUpstreamAndPermittedControlStillWorks);
        check("Incomplete cleanup and frozen final statistics", checks.lifecycle.FinalStatisticsChecks::failedCleanupIsIncompleteAndFinalTotalsFreeze);
        check("DNS reply count and bytes are atomic", checks.lifecycle.FinalStatisticsChecks::dnsReplyCountAndBytesAreOneAtomicObservation);
        check("Classified drops and normal idle termination", checks.lifecycle.FinalStatisticsChecks::classifiedDropsAndExpectedTerminationStayDistinct);
        check("Timed client cleanup retains active capacity", com.chads.localvpn.forward.TimedClientOwnershipChecks::timedCleanupRetainsActiveCapacityWithoutBlockingDeadlines);
        check("Completed writes retire cancellation", checks.proxy.SocketWriteGuardChecks::completedWriteRetiresCancellation);
        check("Write deadline cancellation is exclusive", checks.proxy.SocketWriteGuardChecks::expiredWriteRequestsCancellationOnlyOnce);
        check("Idle UDP expires and capacity recovers", checks.udp.UdpActivityChecks::idleAssociationClosesAndCapacityRecovers);
        check("Outgoing UDP refreshes idle deadline", checks.udp.UdpActivityChecks::successfulOutgoingTrafficRefreshesDeadline);
        check("Incoming UDP refreshes idle deadline", checks.udp.UdpActivityChecks::successfulIncomingTrafficRefreshesDeadline);
        check("Rejected UDP client cannot refresh deadline", checks.udp.UdpActivityChecks::wrongClientCannotKeepAssociationAlive);
        check("UDP control junk cannot refresh deadline", checks.udp.UdpActivityChecks::controlJunkCannotKeepAssociationAlive);
        check("Stalled DNS client response is canceled", checks.dns.DnsClientWriteDeadlineChecks::stalledClientWriteIsCanceled);
        check("DNS cleanup leaves other deadlines responsive", checks.dns.DnsDeadlineCleanupChecks::blockedCleanupCannotDelayOtherDeadlines);
        check("Separate active limit and mixed shutdown", checks.proxy.ProxyCapacityChecks::activeLimitAndMixedShutdown);
        check("Strict canonical IP and port rules", checks.policy.CanonicalRuleChecks::numericRulesRejectAmbiguousInput);
        check("Resolver destination validation", checks.policy.CanonicalRuleChecks::resolverRejectsUnsafeDestinations);
        check("Validated canonical domain rules", checks.policy.CanonicalRuleChecks::domainRulesValidateAndCanonicalize);
        check("Exact errors survive sampled broken logs", checks.lifecycle.ExactObservationChecks::sampledLogsNeverSampleStatistics);
        check("Retired logs and private export", checks.lifecycle.ExactObservationChecks::canceledLogsAndPrivateExport);
        check("Coherent concurrent statistics", checks.lifecycle.ExactObservationChecks::concurrentSnapshotsRemainCoherent);
        check("DNS retry byte totals and final isolation", checks.lifecycle.ExactObservationChecks::dnsRetryBytesAndFinalIsolation);
        check("DNS queue overload and arrival deadline", checks.dns.DnsSchedulingChecks::overloadAndQueueAgeAreBounded);
        check("Slow DNS leaves ordinary UDP responsive", checks.dns.DnsSchedulingChecks::slowDnsDoesNotBlockOrdinaryUdp);
        check("DNS legacy size and negative reply", checks.dns.DnsUdpSizeChecks::legacyBudgetAndNegativeReply);
        check("DNS EDNS and MTU reply budgets", checks.dns.DnsUdpSizeChecks::ednsAndMtuBudgets);
        check("DNS malformed EDNS rejected", checks.dns.DnsUdpSizeChecks::malformedEdnsRejected);
        check("Absolute handshake read deadline", checks.proxy.SocketReadDeadlineChecks::trickleCannotExtendHandshakeReads);
        check("Handshake deadline retires before traffic", checks.proxy.SocketReadDeadlineChecks::completedDeadlineDoesNotLimitActiveTraffic);
        check("Absolute client DNS frame deadline", checks.proxy.SocketReadDeadlineChecks::trickleCannotExtendDnsFrame);
        check("Pending logins leave active capacity", checks.proxy.ProxyCapacityChecks::pendingLoginsDoNotUseActiveSlots);
        check("Failed native join retains dependent resources", NativeDependentCleanupChecks::failedJoinRetainsDependentResources);
        check("Late native join releases dependencies once", NativeDependentCleanupChecks::lateJoinReleasesDependentResourcesOnce);
        check("Uncertain native startup retains dependencies", NativeDependentCleanupChecks::uncertainStartupRetainsDependentResources);
        check("Retired client handler starts no network work", ClientReleaseOwnershipChecks::retiredClientHandlerDoesNotBeginNetworking);
        check("Pending client close retains capacity slot", ClientReleaseOwnershipChecks::pendingClientCloseRetainsCapacitySlot);
        check("Failed client close stops further admission", ClientReleaseOwnershipChecks::failedClientCloseStopsFurtherAdmission);
        check("Incomplete lease stops further acquisitions", BlockedResourceCleanupChecks::incompleteLeaseStopsFurtherAcquisition);
        check("Pending release reuses original operation", BlockedResourceCleanupChecks::pendingReleaseIsObservedWithoutDuplicateClose);
        check("Rejected release retains owner and retries", BlockedResourceCleanupChecks::rejectedReleaseRetainsAndCanRetry);
        check("Nested registries avoid waiting-worker starvation", BlockedResourceCleanupChecks::nestedRegistriesDoNotConsumeWaitingWorkers);
        check("Independent cleanup retains every failure", BlockedResourceCleanupChecks::allIndependentFailuresAreRetained);
        check("Interrupted release observation retains ownership", BlockedResourceCleanupChecks::interruptedWaitDoesNotDiscardOwnership);
        check("Saturated cleanup worker retains rejected owner", BlockedResourceCleanupChecks::saturatedReleaseWorkerNeverDropsOwnership);
        check("Failed late release remains recoverable", BlockedResourceCleanupChecks::failedLateReleaseRemainsRecoverable);
        check("Blocked close permits independent cleanup", BlockedResourceCleanupChecks::blockedCloseDoesNotPreventIndependentRelease);
        check("Stop cancels networking during blocked startup", IndependentCancellationChecks::stopCancelsNetworkingWhileStartupIsBlocked);
        check("Pending cancellation worker retains ownership", IndependentCancellationChecks::pendingCancellationWorkerRetainsSessionOwnership);
        check("Failed cancellation still cleans backend", IndependentCancellationChecks::failedCancellationStillAttemptsBackendCleanup);
        check("Recovery evidence survives repeated Stop", LifecycleFailureProbes::repeatedStopPreservesRecoveryReason);
        check("Lifecycle observer failure is recorded", LifecycleFailureProbes::observerFailureIsRecordedWithoutInterruptingLifecycle);
        check("Proxy listener acquired after construction", LifecycleFailureProbes::proxyDoesNotListenBeforeOwnerCanRegisterIt);
        check("Stalled startup watchdog and late recovery", LifecycleDeadlineChecks::stalledStartupCancelsAndRetainsOwnership);
        check("Stalled health watchdog and late recovery", LifecycleDeadlineChecks::stalledHealthCheckCancelsAndRetainsOwnership);
        check("Overall cleanup deadline and exclusive retry", LifecycleDeadlineChecks::overallCleanupDeadlineDoesNotDuplicateClose);
        check("Retired lifecycle deadlines are ignored", LifecycleDeadlineChecks::staleDeadlinesCannotCancelReplacement);
        check("Rejected watchdog retains ownership", LifecycleDeadlineChecks::rejectedWatchdogNeverCertifiesCleanup);
        check("Pending acquisition prevents false release", ResourceAcquisitionChecks::pendingAcquisitionPreventsFalseRelease);
        check("Canceled registry prevents acquisition", ResourceAcquisitionChecks::canceledRegistryDoesNotBeginAcquisition);
        check("Failed acquisition releases reservation", ResourceAcquisitionChecks::failedAcquisitionReleasesReservation);
        check("Proxy construction has no listener", ResourceAcquisitionChecks::proxyConstructionDoesNotAcquireListener);
        check("Queued startup reserves process resources", CategoryTwoLifecycleChecks::queuedStartClaimsOwnership);
        check("Rejected startup releases reservation", CategoryTwoLifecycleChecks::rejectedStartReleasesReservation);
        check("Rejected cleanup retains ownership", CategoryTwoLifecycleChecks::rejectedCleanupRetainsOwnership);
        check("Rejected health work recovers", CategoryTwoLifecycleChecks::rejectedHealthCheckCanRecover);
        check("Original failure survives cleanup failure", CategoryTwoLifecycleChecks::primaryFailureSurvivesCleanupFailure);
        check("Concurrent lease release is exclusive", CategoryTwoLifecycleChecks::concurrentLeaseCloseIsExclusive);
        check("One hundred lifecycle cycles", CategoryTwoLifecycleChecks::repeatedCyclesReleaseOwners);
        check("Service replacement recovers old owner", ServiceAttachmentChecks::replacementServiceRecoversOriginalOwner);
        check("Native timeout retains owner and recovers", NativeEngineOwnershipChecks::timeoutRetainsOwnerAndLaterJoinRecovers);
        check("Native join failure never becomes success", NativeEngineOwnershipChecks::failedJoinNeverBecomesFalseSuccess);
        check("Uncertain native calls retain interface", NativeEngineOwnershipChecks::uncertainNativeCallsRetainInterface);
        check("Exited native thread still requires join", NativeEngineOwnershipChecks::exitedThreadStillRequiresJoin);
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
