package com.chads.localvpn.vpn;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.content.Intent;
import android.net.VpnService;
import com.chads.localvpn.ui.MainActivity;

public final class VpnNotificationFactory {
    private VpnNotificationFactory() {}

    public static Notification create(VpnService service) {
        NotificationManager manager = service.getSystemService(NotificationManager.class);
        manager.createNotificationChannel(new NotificationChannel("vpn", "Local VPN", NotificationManager.IMPORTANCE_LOW));
        PendingIntent open = PendingIntent.getActivity(service, 0, new Intent(service, MainActivity.class), PendingIntent.FLAG_IMMUTABLE);
        PendingIntent stop = PendingIntent.getService(service, 1,
            new Intent(service, LocalVpnService.class).setAction("stop"), PendingIntent.FLAG_IMMUTABLE);
        return new Notification.Builder(service, "vpn").setSmallIcon(android.R.drawable.ic_lock_lock)
            .setContentTitle("Local VPN").setContentText("Local VPN session active; connectivity unverified")
            .setContentIntent(open).setOngoing(true)
            .addAction(new Notification.Action.Builder(null, "Stop", stop).build()).build();
    }
}
