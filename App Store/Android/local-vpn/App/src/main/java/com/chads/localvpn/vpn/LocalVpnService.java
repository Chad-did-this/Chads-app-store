package com.chads.localvpn.vpn;

import android.content.Intent;
import android.net.VpnService;
import android.os.Handler;
import android.os.Looper;
import com.chads.localvpn.data.ActivityLog;
import com.chads.localvpn.data.SessionMetrics;
import com.chads.localvpn.data.Settings;
import com.chads.localvpn.data.VpnConfiguration;
import com.chads.localvpn.data.VpnMode;
import com.chads.localvpn.vpn.lifecycle.LifecycleSnapshot;
import com.chads.localvpn.vpn.lifecycle.LifecycleState;
import com.chads.localvpn.vpn.lifecycle.SessionLifecycle;
import com.chads.localvpn.vpn.lifecycle.VpnRuntimeStatus;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

public final class LocalVpnService extends VpnService {
    private static final ExecutorService WORKER = Executors.newSingleThreadExecutor();
    private final Handler main = new Handler(Looper.getMainLooper());
    private SessionLifecycle lifecycle;
    private int lastStartId;
    private final Runnable monitor = new Runnable() {
        public void run() {
            lifecycle.poll();
            main.postDelayed(this, 1000);
        }
    };

    @Override public void onCreate() {
        super.onCreate();
        lifecycle = new SessionLifecycle(WORKER, this::stateChanged);
        main.post(monitor);
    }

    private void stateChanged(LifecycleSnapshot next) {
        if (!VpnRuntimeStatus.publish(next)) return;
        ActivityLog.add(next.state == LifecycleState.FAILED ? "ERROR" : "STATE",
            "session=" + next.generation + " " + next.state + " " + next.message);
        main.post(() -> {
            if (lifecycle == null || lifecycle.snapshot() != next || VpnRuntimeStatus.snapshot() != next) return;
            if (next.resourcesReleased && lastStartId > 0) {
                stopForeground(STOP_FOREGROUND_REMOVE);
                stopSelfResult(lastStartId);
            }
        });
    }

    @Override public int onStartCommand(Intent intent, int flags, int startId) {
        lastStartId = startId;
        if (intent == null || "stop".equals(intent.getAction())) {
            lifecycle.stop("Stopped by user");
            return START_NOT_STICKY;
        }
        if (!lifecycle.snapshot().canStart()) return START_NOT_STICKY;
        startForeground(1, VpnNotificationFactory.create(this));
        boolean accepted = lifecycle.start("VPN", token -> {
            SessionMetrics.begin(token);
            VpnConfiguration config = new Settings(this).snapshot();
            if (config.mode == VpnMode.FULL) return new FullTunnel(this, config, token);
            return new PacketVpnSession(this, config, token,
                () -> lifecycle.fail(token, "VPN interface stopped"));
        });
        if (!accepted) lifecycle.stop("Start blocked: previous session cleanup incomplete");
        return START_NOT_STICKY;
    }

    @Override public void onRevoke() {
        lifecycle.stop("VPN permission revoked");
        super.onRevoke();
    }

    @Override public void onDestroy() {
        main.removeCallbacks(monitor);
        lifecycle.destroy();
        super.onDestroy();
    }
}
