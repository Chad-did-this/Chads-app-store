package com.chads.localvpn.vpn;

import android.content.Intent;
import android.net.VpnService;
import android.os.Handler;
import android.os.Looper;
import com.chads.localvpn.data.VpnActivityLog;
import com.chads.localvpn.data.VpnSessionStatistics;
import com.chads.localvpn.data.SavedVpnSettings;
import com.chads.localvpn.data.VpnConfiguration;
import com.chads.localvpn.data.VpnOperatingMode;
import com.chads.localvpn.vpn.lifecycle.ManagedVpnSession;
import com.chads.localvpn.vpn.lifecycle.VpnSessionCancellationToken;
import com.chads.localvpn.vpn.lifecycle.VpnLifecycleStatusSnapshot;
import com.chads.localvpn.vpn.lifecycle.VpnLifecycleState;
import com.chads.localvpn.vpn.lifecycle.VpnSessionLifecycleManager;
import com.chads.localvpn.vpn.lifecycle.VpnRuntimeStatus;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

public final class LocalVpnService extends VpnService {

    public static final String START_VPN_SERVICE_ACTION = "start";
    public static final String STOP_VPN_SERVICE_ACTION = "stop";

    private static final ExecutorService VPN_SESSION_LIFECYCLE_WORKER = Executors.newSingleThreadExecutor();
    private static final int SESSION_HEALTH_CHECK_INTERVAL_MILLISECONDS = 1000;
    private static final int VPN_FOREGROUND_NOTIFICATION_ID = 1;
    private final Handler mainThreadHandler = new Handler(Looper.getMainLooper());
    private VpnSessionLifecycleManager sessionLifecycleManager;
    private int lastServiceStartRequestId;
    private final Runnable sessionHealthMonitor = new Runnable() {
        public void run() {
            sessionLifecycleManager.scheduleSessionHealthCheck();
            mainThreadHandler.postDelayed(this, SESSION_HEALTH_CHECK_INTERVAL_MILLISECONDS);
        }
    };

    @Override
    public void onCreate() {

        super.onCreate();
        sessionLifecycleManager = new VpnSessionLifecycleManager(VPN_SESSION_LIFECYCLE_WORKER, this::onSessionStateChanged);
        mainThreadHandler.post(sessionHealthMonitor);
    }

    private void onSessionStateChanged(VpnLifecycleStatusSnapshot newLifecycleStatus) {

        if (!VpnRuntimeStatus.publishRuntimeStatusIfNewer(newLifecycleStatus)) {
            return;
        }

        recordSessionStateChange(newLifecycleStatus);

        mainThreadHandler.post(() -> stopForegroundServiceIfSessionReleased(newLifecycleStatus));
    }

    private void recordSessionStateChange(VpnLifecycleStatusSnapshot newLifecycleStatus) {

        String eventType = newLifecycleStatus.lifecycleState == VpnLifecycleState.FAILED ? "ERROR" : "STATE";

        VpnActivityLog.recordActivityLogEvent(eventType,
            "session=" + newLifecycleStatus.sessionGenerationId + " " + newLifecycleStatus.lifecycleState + " " + newLifecycleStatus.statusMessage);
    }

    private void stopForegroundServiceIfSessionReleased(VpnLifecycleStatusSnapshot newLifecycleStatus) {

        if (!isCurrentSessionStatus(newLifecycleStatus)) {
            return;
        }

        if (newLifecycleStatus.areSessionResourcesReleased && lastServiceStartRequestId > 0) {

            stopForeground(STOP_FOREGROUND_REMOVE);

            stopSelfResult(lastServiceStartRequestId);
        }
    }

    private boolean isCurrentSessionStatus(VpnLifecycleStatusSnapshot newLifecycleStatus) {

        return sessionLifecycleManager != null
            && sessionLifecycleManager.getCurrentLifecycleStatus() == newLifecycleStatus
            && VpnRuntimeStatus.getCurrentRuntimeStatus() == newLifecycleStatus;
    }

    @Override
    public int onStartCommand(Intent intent, int flags, int startId) {

        lastServiceStartRequestId = startId;

        if (isStopServiceCommand(intent)) {

            sessionLifecycleManager.requestVpnSessionStop("Stopped by user");

            return START_NOT_STICKY;
        }

        startVpnSessionIfAllowed();

        return START_NOT_STICKY;
    }

    private boolean isStopServiceCommand(Intent serviceCommandIntent) {

        return serviceCommandIntent == null || STOP_VPN_SERVICE_ACTION.equals(serviceCommandIntent.getAction());
    }

    private void startVpnSessionIfAllowed() {

        if (!sessionLifecycleManager.getCurrentLifecycleStatus().canStartFromLifecycleSnapshot()) {
            return;
        }

        startForeground(VPN_FOREGROUND_NOTIFICATION_ID, VpnNotificationFactory.createVpnForegroundNotification(this));

        boolean sessionStartAccepted = sessionLifecycleManager.requestVpnSessionStart(
            "VPN", this::createSessionFromSavedConfiguration);

        if (!sessionStartAccepted) {

            sessionLifecycleManager.requestVpnSessionStop("Start blocked: previous session cleanup incomplete");
        }
    }

    private ManagedVpnSession createSessionFromSavedConfiguration(
            VpnSessionCancellationToken sessionCancellationToken) {

        VpnSessionStatistics.resetStatisticsForNewSession(sessionCancellationToken);

        VpnConfiguration savedVpnConfiguration = new SavedVpnSettings(this).loadSavedVpnConfiguration();

        if (savedVpnConfiguration.operatingMode == VpnOperatingMode.FULL) {
            return new FullTrafficVpnSession(this, savedVpnConfiguration, sessionCancellationToken);
        }

        return new PacketVpnSession(this, savedVpnConfiguration, sessionCancellationToken,
            () -> sessionLifecycleManager.reportSessionFailureAndRequestShutdown(sessionCancellationToken, "VPN interface stopped"));
    }

    @Override
    public void onRevoke() {

        sessionLifecycleManager.requestVpnSessionStop("VPN permission revoked");
        super.onRevoke();
    }

    @Override
    public void onDestroy() {

        mainThreadHandler.removeCallbacks(sessionHealthMonitor);
        sessionLifecycleManager.handleServiceDestruction();
        super.onDestroy();
    }
}
