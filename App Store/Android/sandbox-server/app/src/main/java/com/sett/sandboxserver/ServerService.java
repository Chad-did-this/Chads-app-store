package com.sett.sandboxserver;

import android.app.*;
import android.content.*;
import android.os.IBinder;
import java.io.IOException;

public final class ServerService extends Service {
    private static final String CHANNEL = "sandbox_server";
    static final String START_PUBLIC = "com.sett.sandboxserver.START_PUBLIC";
    private static final String STOP = "com.sett.sandboxserver.STOP_LOCAL";
    static volatile LocalHttpServer server;
    static final TunnelManager tunnel = new TunnelManager();
    static volatile String state = "Offline";

    @Override public IBinder onBind(Intent intent) { return null; }

    @Override public int onStartCommand(Intent intent, int flags, int startId) {
        if (intent != null && STOP.equals(intent.getAction())) {
            shutdown(); stopSelf(); return START_NOT_STICKY;
        }

        NotificationManager nm = getSystemService(NotificationManager.class);
        nm.createNotificationChannel(new NotificationChannel(CHANNEL, "Server operation", NotificationManager.IMPORTANCE_LOW));
        Intent launch = new Intent(this, MainActivity.class);
        Intent stop = new Intent(this, ServerService.class).setAction(STOP);
        PendingIntent openApp = PendingIntent.getActivity(this, 1, launch, PendingIntent.FLAG_IMMUTABLE);
        PendingIntent stopApp = PendingIntent.getService(this, 2, stop, PendingIntent.FLAG_IMMUTABLE);
        Notification notice = new Notification.Builder(this, CHANNEL)
                .setSmallIcon(android.R.drawable.ic_menu_upload)
                .setContentTitle("Sandbox Server")
                .setContentText("Read-only HTTP server • tap to manage public access")
                .setOngoing(true)
                .setContentIntent(openApp)
                .addAction(new Notification.Action.Builder(null, "Stop", stopApp).build())
                .build();
        startForeground(8787, notice);

        if (server == null) {
            LocalHttpServer candidate = null;
            try {
                candidate = new LocalHttpServer(new Store(getFilesDir().toPath()));
                candidate.start(3000, true);
                server = candidate;
                state = "Local server running";
            } catch (IOException | RuntimeException e) {
                if (candidate != null) candidate.stop();
                state = "Failed to start — port or storage error";
                stopSelf();
            }
        }
        if (server != null && intent != null && START_PUBLIC.equals(intent.getAction()))
            tunnel.start(this);
        return START_NOT_STICKY;
    }

    private void shutdown() {
        tunnel.stop();
        LocalHttpServer previous = server;
        server = null;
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
