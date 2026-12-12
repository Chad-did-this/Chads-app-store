package com.chads.localvpn.vpn;

import android.content.Intent;
import android.app.NotificationManager;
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
    private static final VpnSessionLifecycleManager PROCESS_SESSION_MANAGER =
        new VpnSessionLifecycleManager(VPN_SESSION_LIFECYCLE_WORKER, null);
    private static final int SESSION_HEALTH_CHECK_INTERVAL_MILLISECONDS = 1000;
    private static final int VPN_FOREGROUND_NOTIFICATION_ID = 1;
    private final Handler mainThreadHandler = new Handler(Looper.getMainLooper());
    private VpnSessionLifecycleManager sessionLifecycleManager;
    private int lastServiceStartRequestId;
    private boolean foregroundNotificationStarted;
    private volatile long serviceAttachmentId;
    private volatile boolean serviceDestroyed;
    private final Runnable sessionHealthMonitor = new Runnable() {
        public void run() {
            sessionLifecycleManager.scheduleSessionHealthCheck();
            mainThreadHandler.postDelayed(this, SESSION_HEALTH_CHECK_INTERVAL_MILLISECONDS);
        }
    };

    @Override
    public void onCreate() {

        super.onCreate();
        sessionLifecycleManager = PROCESS_SESSION_MANAGER;
        serviceAttachmentId = sessionLifecycleManager.attachServiceObserver(this::onSessionStateChanged);
        onSessionStateChanged(sessionLifecycleManager.getCurrentLifecycleStatus());
        mainThreadHandler.post(sessionHealthMonitor);
    }

    private void onSessionStateChanged(VpnLifecycleStatusSnapshot newLifecycleStatus) {

        if (!isAttachedService() || sessionLifecycleManager.getCurrentLifecycleStatus() != newLifecycleStatus) {
            return;
        }

        recordSessionStateChange(newLifecycleStatus);

        mainThreadHandler.post(() -> updateForegroundServiceForSessionStatus(newLifecycleStatus));
    }

    private void recordSessionStateChange(VpnLifecycleStatusSnapshot newLifecycleStatus) {

        String eventType = newLifecycleStatus.lifecycleState == VpnLifecycleState.FAILED ? "ERROR" : "STATE";

        VpnActivityLog.recordActivityLogEvent(eventType,
            "session=" + newLifecycleStatus.sessionGenerationId + " " + newLifecycleStatus.lifecycleState + " " + newLifecycleStatus.statusMessage);
    }

    private void updateForegroundServiceForSessionStatus(VpnLifecycleStatusSnapshot newLifecycleStatus) {

        if (!isCurrentSessionStatus(newLifecycleStatus)) {
            return;
        }

        if (!newLifecycleStatus.areSessionResourcesReleased && foregroundNotificationStarted) {
            try {
                getSystemService(NotificationManager.class).notify(VPN_FOREGROUND_NOTIFICATION_ID,
                    VpnNotificationFactory.createVpnForegroundNotification(this, newLifecycleStatus.statusMessage));
            } catch (RuntimeException notificationFailure) {
                recordNotificationFailure(notificationFailure);
            }
        }

        stopForegroundServiceIfSessionReleased(newLifecycleStatus);
    }

    private void recordNotificationFailure(RuntimeException notificationFailure) {

        VpnActivityLog.recordActivityLogEvent("ERROR",
            "VPN notification failed: " + notificationFailure.getClass().getSimpleName());
    }

    private void startForegroundNotification(String statusMessage) {

        startForeground(VPN_FOREGROUND_NOTIFICATION_ID,
            VpnNotificationFactory.createVpnForegroundNotification(this, statusMessage));
        foregroundNotificationStarted = true;
    }

    private void stopForegroundServiceIfSessionReleased(VpnLifecycleStatusSnapshot newLifecycleStatus) {

        if (!isCurrentSessionStatus(newLifecycleStatus)) {
            return;
        }

        if (newLifecycleStatus.areSessionResourcesReleased && lastServiceStartRequestId > 0) {

            stopForeground(STOP_FOREGROUND_REMOVE);
            foregroundNotificationStarted = false;

            stopSelfResult(lastServiceStartRequestId);
        }
    }

    private boolean isCurrentSessionStatus(VpnLifecycleStatusSnapshot newLifecycleStatus) {

        return isAttachedService()
            && sessionLifecycleManager.getCurrentLifecycleStatus() == newLifecycleStatus
            && VpnRuntimeStatus.getCurrentRuntimeStatus() == newLifecycleStatus;
    }

    @Override
    public int onStartCommand(Intent intent, int flags, int startId) {

        lastServiceStartRequestId = startId;

        if (!isAttachedService()) {
            return START_NOT_STICKY;
        }

        VpnLifecycleStatusSnapshot currentStatus = sessionLifecycleManager.getCurrentLifecycleStatus();

        if (!currentStatus.areSessionResourcesReleased && !foregroundNotificationStarted) {
            try {
                startForegroundNotification(currentStatus.statusMessage);
            } catch (RuntimeException notificationFailure) {
                recordNotificationFailure(notificationFailure);
                sessionLifecycleManager.requestVpnSessionStop("Foreground notification unavailable");
                return START_NOT_STICKY;
            }
        }

        String requestedAction = intent == null ? null : intent.getAction();

        if (STOP_VPN_SERVICE_ACTION.equals(requestedAction)) {
            sessionLifecycleManager.requestVpnSessionStop("Stopped by user");
        } else if (START_VPN_SERVICE_ACTION.equals(requestedAction)) {
            startVpnSessionIfAllowed();
        } else {
            stopForegroundServiceIfSessionReleased(sessionLifecycleManager.getCurrentLifecycleStatus());
        }

        return START_NOT_STICKY;
    }

    private boolean isAttachedService() {

        return !serviceDestroyed && sessionLifecycleManager != null
            && sessionLifecycleManager.isServiceObserverAttached(serviceAttachmentId);
    }

    private void startVpnSessionIfAllowed() {

        if (!sessionLifecycleManager.getCurrentLifecycleStatus().canStartFromLifecycleSnapshot()) {
            return;
        }

        VpnConfiguration requestedConfiguration;

        try {
            if (VpnService.prepare(this) != null) {
                sessionLifecycleManager.rejectVpnStartRequest("VPN permission unavailable");
                return;
            }

            requestedConfiguration = new SavedVpnSettings(this).loadSavedVpnConfiguration();
            startForegroundNotification("Starting Local VPN; connectivity unverified");
        } catch (RuntimeException preparationFailure) {
            sessionLifecycleManager.rejectVpnStartRequest(
                "VPN preparation failed: " + preparationFailure.getClass().getSimpleName());
            return;
        }

        boolean sessionStartAccepted = sessionLifecycleManager.requestVpnSessionStart(
            "VPN", token -> createConfiguredSession(requestedConfiguration, token));

        if (!sessionStartAccepted) {
            stopForegroundServiceIfSessionReleased(sessionLifecycleManager.getCurrentLifecycleStatus());
        }
    }

    private ManagedVpnSession createConfiguredSession(VpnConfiguration requestedConfiguration,
            VpnSessionCancellationToken sessionCancellationToken) throws java.io.IOException {

        VpnSessionStatistics.resetStatisticsForNewSession(sessionCancellationToken);

        if (requestedConfiguration.operatingMode == VpnOperatingMode.FULL) {
            return new FullTrafficVpnSession(this, requestedConfiguration, sessionCancellationToken);
        }

        return new PacketVpnSession(this, requestedConfiguration, sessionCancellationToken,
            () -> sessionLifecycleManager.reportSessionFailureAndRequestShutdown(sessionCancellationToken, "VPN interface stopped"));
    }

    @Override
    public void onRevoke() {

        if (isAttachedService()) {
            sessionLifecycleManager.requestVpnSessionStop("VPN permission revoked");
        }
        super.onRevoke();
    }

    @Override
    public void onDestroy() {

        mainThreadHandler.removeCallbacks(sessionHealthMonitor);
        serviceDestroyed = true;
        sessionLifecycleManager.detachServiceObserver(serviceAttachmentId);
        super.onDestroy();
    }
}
