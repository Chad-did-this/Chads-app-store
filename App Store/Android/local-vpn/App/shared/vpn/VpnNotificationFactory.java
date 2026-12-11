package com.chads.localvpn.vpn;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.content.Intent;
import android.net.VpnService;
import com.chads.localvpn.ui.MainActivity;

public final class VpnNotificationFactory {

    private static final String VPN_NOTIFICATION_CHANNEL_ID = "vpn";
    private static final int OPEN_APPLICATION_REQUEST_CODE = 0;
    private static final int STOP_VPN_REQUEST_CODE = 1;

    private VpnNotificationFactory() {}

    public static Notification createVpnForegroundNotification(VpnService vpnService, String sessionStatusMessage) {

        createVpnNotificationChannel(vpnService);

        PendingIntent openApplicationAction = createOpenApplicationAction(vpnService);

        PendingIntent stopVpnAction = createStopVpnAction(vpnService);

        return new Notification.Builder(vpnService, VPN_NOTIFICATION_CHANNEL_ID)
            .setSmallIcon(android.R.drawable.ic_lock_lock)
            .setContentTitle("Local VPN")
            .setContentText(sessionStatusMessage)
            .setStyle(new Notification.BigTextStyle().bigText(sessionStatusMessage))
            .setContentIntent(openApplicationAction)
            .setOngoing(true)
            .addAction(new Notification.Action.Builder(null, "Stop", stopVpnAction).build())
            .build();
    }

    private static void createVpnNotificationChannel(VpnService vpnService) {

        NotificationManager notificationManager =
            vpnService.getSystemService(NotificationManager.class);

        notificationManager.createNotificationChannel(new NotificationChannel(
            VPN_NOTIFICATION_CHANNEL_ID, "Local VPN", NotificationManager.IMPORTANCE_LOW));
    }

    private static PendingIntent createOpenApplicationAction(VpnService vpnService) {

        return PendingIntent.getActivity(vpnService, OPEN_APPLICATION_REQUEST_CODE,
            new Intent(vpnService, MainActivity.class), PendingIntent.FLAG_IMMUTABLE);
    }

    private static PendingIntent createStopVpnAction(VpnService vpnService) {

        return PendingIntent.getService(vpnService, STOP_VPN_REQUEST_CODE,
            new Intent(vpnService, LocalVpnService.class).setAction(LocalVpnService.STOP_VPN_SERVICE_ACTION),
            PendingIntent.FLAG_IMMUTABLE);
    }
}
