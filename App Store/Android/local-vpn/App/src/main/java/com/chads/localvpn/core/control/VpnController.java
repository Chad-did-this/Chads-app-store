package com.chads.localvpn.core.control;

import android.app.Activity;
import android.content.Intent;
import android.net.VpnService;
import android.widget.Toast;
import com.chads.localvpn.data.ActivityLog;
import com.chads.localvpn.data.Settings;
import com.chads.localvpn.vpn.LocalVpnService;

public final class VpnController {
    private static final int VPN_PERMISSION = 10;
    private final Activity activity;
    private final Settings settings;

    public VpnController(Activity activity, Settings settings) {
        this.activity = activity;
        this.settings = settings;
    }

    public void selectMode(String mode) {
        settings.save(mode, settings.domains(), settings.resolver(), settings.apps());
    }

    public void start() {
        if (!ActivityLog.status.equals("Stopped")) {
            message("Stop VPN before restarting");
            return;
        }

        if (settings.mode().equals("firewall") && settings.apps().isEmpty()) {
            message("Choose apps in App Firewall first");
            return;
        }

        Intent request = VpnService.prepare(activity);
        if (request != null) activity.startActivityForResult(request, VPN_PERMISSION);
        else launch();
    }

    public void stop() {
        activity.startService(new Intent(activity, LocalVpnService.class).setAction("stop"));
    }

    public void permissionResult(int request, int result) {
        if (request == VPN_PERMISSION && result == Activity.RESULT_OK) launch();
    }

    private void launch() {
        activity.startForegroundService(new Intent(activity, LocalVpnService.class).setAction("start"));
    }

    private void message(String text) {
        Toast.makeText(activity, text, Toast.LENGTH_SHORT).show();
    }
}
