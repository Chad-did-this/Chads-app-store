package checks.lifecycle;

import checks.support.TestExpectations;
import com.chads.localvpn.vpn.lifecycle.VpnLifecycleState;
import com.chads.localvpn.vpn.lifecycle.VpnRuntimeStatus;
import com.chads.localvpn.vpn.lifecycle.VpnSessionLifecycleManager;

public final class ServiceAttachmentChecks {

    private ServiceAttachmentChecks() {}

    public static void replacementServiceRecoversOriginalOwner() {
        CategoryTwoLifecycleChecks.ControlledWorker worker = new CategoryTwoLifecycleChecks.ControlledWorker();
        CategoryTwoLifecycleChecks.ControlledSession session = new CategoryTwoLifecycleChecks.ControlledSession();
        session.failClose = true;
        VpnSessionLifecycleManager manager = new VpnSessionLifecycleManager(worker, null);
        long oldService = manager.attachServiceObserver(ignored -> {});
        manager.requestVpnSessionStart("session", token -> session);
        worker.drain();
        manager.detachServiceObserver(oldService);
        worker.drain();
        long replacementService = manager.attachServiceObserver(ignored -> {});
        try {
            TestExpectations.require(!manager.isServiceObserverAttached(oldService), "Old service loses command authority");
            TestExpectations.require(manager.isServiceObserverAttached(replacementService), "Replacement attaches to existing owner");
            TestExpectations.require(!VpnRuntimeStatus.getCurrentRuntimeStatus().areSessionResourcesReleased,
                "Service recreation keeps retained-resource state visible");
            TestExpectations.require(!manager.requestVpnSessionStart("unsafe", token -> session), "Replacement cannot overlap old resources");
            session.failClose = false;
            worker.drain();
            TestExpectations.require(manager.getCurrentLifecycleStatus().areSessionResourcesReleased,
                "Replacement's recovery closes old resources");
            manager.requestVpnSessionStart("new", token -> new CategoryTwoLifecycleChecks.ControlledSession());
            worker.drain();
            manager.detachServiceObserver(oldService);
            worker.drain();
            TestExpectations.require(manager.getCurrentLifecycleStatus().lifecycleState == VpnLifecycleState.RUNNING_UNVERIFIED,
                "Late destruction of old service cannot cancel new session");
        } finally {
            session.failClose = false;
            manager.detachServiceObserver(replacementService);
            manager.requestVpnSessionStop("Test cleanup");
            worker.drain();
        }
    }
}
