package com.sett.sandboxserver;

import android.app.*;
import android.content.*;
import android.os.Handler;
import android.os.IBinder;
import android.os.Looper;
import java.io.IOException;

public final class ServerService extends Service {
    private static final String CHANNEL = "sandbox_server";
    private static final int NOTICE_ID = 8787;
    static final String START_PUBLIC = "com.sett.sandboxserver.START_PUBLIC";
    static final String START_DIRECT = "com.sett.sandboxserver.START_DIRECT";
    private static final String STOP = "com.sett.sandboxserver.STOP_LOCAL";
    static volatile LocalHttpServer server;
    static final TunnelManager tunnel = new TunnelManager();
    static volatile RequestLog activity = new RequestLog();
    static volatile String state = "Offline";
    static volatile String directHost = "";

    static String directUrl() {
        return directHost.isEmpty() || server == null ? "" : DirectAddress.url(directHost, LocalHttpServer.PORT);
    }
    static String publicStatus() {
        return directUrl().isEmpty() ? tunnel.status() : "Direct HTTP · external access unverified";
    }

    private final Handler handler = new Handler(Looper.getMainLooper());
    private long lastNoticeRevision = -1;
    private String lastPublicStatus = "";
    private final Runnable refreshNotice = new Runnable() {
        @Override public void run() {
            if (server == null) return;
            if (!directHost.isEmpty() && !DirectNetwork.candidates(ServerService.this).contains(directHost)) {
                shutdown();
                state = "Direct address changed — restart server";
                stopSelf();
                return;
            }
            RequestLog.Snapshot snapshot = activity.snapshot();
            String publicState = publicStatus();
            if (snapshot.revision() != lastNoticeRevision || !publicState.equals(lastPublicStatus)) {
                lastNoticeRevision = snapshot.revision();
                lastPublicStatus = publicState;
                getSystemService(NotificationManager.class).notify(NOTICE_ID, notification(snapshot));
            }
            handler.postDelayed(this, 2000);
        }
    };

    @Override public IBinder onBind(Intent intent) { return null; }

    private Notification notification(RequestLog.Snapshot snapshot) {
        Intent launch = new Intent(this, MainActivity.class);
        Intent stop = new Intent(this, ServerService.class).setAction(STOP);
        PendingIntent openApp = PendingIntent.getActivity(this, 1, launch, PendingIntent.FLAG_IMMUTABLE);
        PendingIntent stopApp = PendingIntent.getService(this, 2, stop, PendingIntent.FLAG_IMMUTABLE);
        String summary = snapshot.requests() + " requests · " + snapshot.rejected() + " rejected";
        RequestLog.Event latest = snapshot.latest();
        String detail = latest == null ? "Waiting for requests" : "Last: " + latest.operation() + " · " + latest.outcome();
        return new Notification.Builder(this, CHANNEL)
                .setSmallIcon(android.R.drawable.ic_menu_upload)
                .setContentTitle("Sandbox Server · " + summary)
                .setContentText(detail)
                .setStyle(new Notification.BigTextStyle().bigText(detail + "\n" + publicStatus()))
                .setOngoing(true)
                .setOnlyAlertOnce(true)
                .setContentIntent(openApp)
                .addAction(new Notification.Action.Builder(null, "Stop all", stopApp).build())
                .build();
    }

    @Override public int onStartCommand(Intent intent, int flags, int startId) {
        if (intent != null && STOP.equals(intent.getAction())) {
            shutdown(); stopSelf(); return START_NOT_STICKY;
        }

        NotificationManager nm = getSystemService(NotificationManager.class);
        nm.createNotificationChannel(new NotificationChannel(CHANNEL, "Server activity", NotificationManager.IMPORTANCE_LOW));
        startForeground(NOTICE_ID, notification(activity.snapshot()));

        if (server == null) {
            boolean direct = intent != null && START_DIRECT.equals(intent.getAction());
            LocalHttpServer candidate = null;
            try {
                RequestLog newSession = new RequestLog();
                String host = "127.0.0.1";
                if (direct) {
                    java.util.List<String> available = DirectNetwork.candidates(this);
                    if (available.isEmpty()) {
                        state = "No public IP on active network";
                        stopForeground(STOP_FOREGROUND_REMOVE);
                        stopSelf();
                        return START_NOT_STICKY;
                    }
                    String requested = intent.getStringExtra("directHost");
                    if (requested != null && !requested.isEmpty() && !available.contains(requested)) {
                        state = "Direct address changed — restart server";
                        stopForeground(STOP_FOREGROUND_REMOVE);
                        stopSelf();
                        return START_NOT_STICKY;
                    }
                    host = requested == null || requested.isEmpty() ? available.get(0) : requested;
                }
                candidate = new LocalHttpServer(new Store(getFilesDir().toPath()), newSession, host, direct);
                candidate.start(3000, true);
                activity = newSession;
                server = candidate;
                directHost = direct ? host : "";
                state = direct ? "Direct HTTP listening" : "Local server running";
            } catch (IOException | RuntimeException e) {
                if (candidate != null) candidate.stop();
                state = direct ? "Direct start failed — address or port unavailable" : "Failed to start — port or storage error";
                stopSelf();
            }
        }
        if (server != null && directHost.isEmpty() && intent != null && START_PUBLIC.equals(intent.getAction()))
            tunnel.start(this, server.probeToken);
        handler.removeCallbacks(refreshNotice);
        lastNoticeRevision = -1;
        handler.post(refreshNotice);
        return START_NOT_STICKY;
    }

    private void shutdown() {
        handler.removeCallbacks(refreshNotice);
        tunnel.stop();
        LocalHttpServer previous = server;
        server = null;
        directHost = "";
        if (previous != null) {
            previous.stop();
            state = "Offline";
        }
        stopForeground(STOP_FOREGROUND_REMOVE);
    }

    @Override public void onTimeout(int startId, int fgsType) {
        shutdown();
        state = "Offline — Android background time limit";
        stopSelf();
    }
    @Override public void onDestroy() { shutdown(); super.onDestroy(); }
}
