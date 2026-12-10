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
import com.chads.localvpn.vpn.lifecycle.VpnLifecycleStatusSnapshot;
import com.chads.localvpn.vpn.lifecycle.VpnLifecycleState;
import com.chads.localvpn.vpn.lifecycle.VpnSessionLifecycleManager;
import com.chads.localvpn.vpn.lifecycle.VpnRuntimeStatus;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

public final class LocalVpnService extends VpnService {
    private static final ExecutorService WORKER = Executors.newSingleThreadExecutor();
    private final Handler mainThreadHandler = new Handler(Looper.getMainLooper());
    private VpnSessionLifecycleManager sessionLifecycleManager;
    private int lastStartId;
    private final Runnable sessionHealthMonitor = new Runnable() {
        public void run() {
            sessionLifecycleManager.scheduleSessionHealthCheck();
            mainThreadHandler.postDelayed(this, 1000);
        }
    };

    @Override
    public void onCreate() {
        super.onCreate();
        sessionLifecycleManager = new VpnSessionLifecycleManager(WORKER, this::onSessionStateChanged);
        mainThreadHandler.post(sessionHealthMonitor);
    }

    private void onSessionStateChanged(VpnLifecycleStatusSnapshot newLifecycleStatus) {
        if (!VpnRuntimeStatus.publishRuntimeStatusIfNewer(newLifecycleStatus)) {
            return;
        }
        VpnActivityLog.recordActivityLogEvent(newLifecycleStatus.state == VpnLifecycleState.FAILED ? "ERROR" : "STATE",
            "session=" + newLifecycleStatus.generation + " " + newLifecycleStatus.state + " " + newLifecycleStatus.message);
        mainThreadHandler.post(() -> {
            if (sessionLifecycleManager == null || sessionLifecycleManager.getCurrentLifecycleStatus() != newLifecycleStatus || VpnRuntimeStatus.getCurrentRuntimeStatus() != newLifecycleStatus) {
                return;
            }
            if (newLifecycleStatus.resourcesReleased && lastStartId > 0) {
                stopForeground(STOP_FOREGROUND_REMOVE);
                stopSelfResult(lastStartId);
            }
        });
    }

    @Override
    public int onStartCommand(Intent intent, int flags, int startId) {
        lastStartId = startId;
        if (intent == null || "stop".equals(intent.getAction())) {
            sessionLifecycleManager.requestVpnSessionStop("Stopped by user");
            return START_NOT_STICKY;
        }
        if (!sessionLifecycleManager.getCurrentLifecycleStatus().canStart()) {
            return START_NOT_STICKY;
        }
        startForeground(1, VpnNotificationFactory.create(this));
        boolean sessionStartAccepted = sessionLifecycleManager.requestVpnSessionStart("VPN", sessionCancellationToken -> {
            VpnSessionStatistics.resetStatisticsForNewSession(sessionCancellationToken);
            VpnConfiguration savedVpnConfiguration = new SavedVpnSettings(this).loadSavedVpnConfiguration();
            if (savedVpnConfiguration.operatingMode == VpnOperatingMode.FULL) {
                return new FullTrafficVpnSession(this, savedVpnConfiguration, sessionCancellationToken);
            }

            return new PacketVpnSession(this, savedVpnConfiguration, sessionCancellationToken,
                () -> sessionLifecycleManager.reportSessionFailureAndRequestShutdown(sessionCancellationToken, "VPN interface stopped"));
        });
        if (!sessionStartAccepted) {
            sessionLifecycleManager.requestVpnSessionStop("Start blocked: previous session cleanup incomplete");
        }
        return START_NOT_STICKY;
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
