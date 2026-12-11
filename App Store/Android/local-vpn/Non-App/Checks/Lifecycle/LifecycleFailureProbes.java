package checks.lifecycle;

import checks.support.LoopbackProtection;
import checks.support.ProxyFixture;
import checks.support.TestExpectations;
import com.chads.localvpn.data.VpnActivityLog;
import com.chads.localvpn.forward.LocalSocksServer;
import com.chads.localvpn.vpn.lifecycle.VpnSessionLifecycleManager;

public final class LifecycleFailureProbes {

    private LifecycleFailureProbes() {}

    public static void repeatedStopPreservesRecoveryReason() {

        CategoryTwoLifecycleChecks.ControlledWorker worker = new CategoryTwoLifecycleChecks.ControlledWorker();
        CategoryTwoLifecycleChecks.ControlledSession session = new CategoryTwoLifecycleChecks.ControlledSession();
        session.failStart = true;
        session.failClose = true;
        VpnSessionLifecycleManager manager = new VpnSessionLifecycleManager(worker, ignored -> {});
        manager.requestVpnSessionStart("fixture", token -> session);
        worker.drain();
        session.failClose = false;
        manager.requestVpnSessionStop("Recovery request");
        worker.drain();
        manager.requestVpnSessionStop("Repeated stop after recovery");

        TestExpectations.require(manager.getCurrentLifecycleStatus().statusMessage.contains("Startup failed"),
            "Original failure survives recovery");
        TestExpectations.require(manager.getCurrentLifecycleStatus().statusMessage.contains("cleanup recovered"),
            "Repeated stop preserves successful recovery evidence");
    }

    public static void observerFailureIsRecordedWithoutInterruptingLifecycle() {

        VpnActivityLog.clearActivityLog();
        CategoryTwoLifecycleChecks.ControlledWorker worker = new CategoryTwoLifecycleChecks.ControlledWorker();
        VpnSessionLifecycleManager manager = new VpnSessionLifecycleManager(worker, ignored -> {
            throw new IllegalStateException("Controlled observer failure");
        });

        try {
            TestExpectations.require(manager.requestVpnSessionStart("fixture", token -> new CategoryTwoLifecycleChecks.ControlledSession()),
                "Observer failure does not reject valid start");
            worker.drain();
            TestExpectations.require(VpnActivityLog.getActivityLogText().contains("Lifecycle observer failed: IllegalStateException"),
                "Observer failure has bounded diagnostic without exception detail");
        } finally {
            manager.requestVpnSessionStop("Test cleanup");
            worker.drain();
        }

        TestExpectations.require(VpnSessionLifecycleManager.areVpnResourcesAvailable(), "Observer failure does not prevent cleanup");
    }

    public static void proxyDoesNotListenBeforeOwnerCanRegisterIt() throws Exception {

        LocalSocksServer proxy = new LocalSocksServer(new LoopbackProtection(), ProxyFixture.policy("", ""));

        try {
            try {
                proxy.getProxyListeningPort();
                throw new AssertionError("Constructor acquired listener before returning ownership");
            } catch (IllegalStateException expectedUnstartedProxy) {
                TestExpectations.require(!proxy.isProxyHealthy(), "Unstarted proxy has no running acceptor");
            }
        } finally {
            proxy.close();
        }
    }
}
