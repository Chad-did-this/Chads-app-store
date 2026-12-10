package com.chads.localvpn.core.control;

import android.app.Activity;
import android.content.Intent;
import android.net.VpnService;
import android.widget.Toast;
import com.chads.localvpn.data.VpnActivityLog;
import com.chads.localvpn.data.SavedVpnSettings;
import com.chads.localvpn.data.VpnOperatingMode;
import com.chads.localvpn.vpn.lifecycle.VpnRuntimeStatus;
import com.chads.localvpn.vpn.LocalVpnService;

public final class VpnController {
    private static final int VPN_PERMISSION = 10;
    private final Activity activity;
    private final SavedVpnSettings settings;
    private boolean permissionPending;

    public VpnController(Activity activity, SavedVpnSettings settings) {
        this.activity = activity;
        this.settings = settings;
    }

    public void selectMode(String mode) {
        settings.save(mode, settings.domains(), settings.resolver(), settings.apps());
    }

    public void start() {
        if (permissionPending || !VpnRuntimeStatus.canStart()) {
            message("Wait for the current VPN session to stop");
            return;
        }

        try { VpnOperatingMode.parse(settings.mode()); }
        catch (IllegalArgumentException invalidMode) { message(invalidMode.getMessage()); return; }

        if (settings.mode().equals("firewall") && settings.apps().isEmpty()) {
            message("Choose apps in App Firewall first");
            return;
        }

        Intent request = VpnService.prepare(activity);
        if (request != null) {
            permissionPending = true;
            activity.startActivityForResult(request, VPN_PERMISSION);
        }
        else launch();
    }

    public void stop() {
        activity.startService(new Intent(activity, LocalVpnService.class).setAction("stop"));
    }

    public void permissionResult(int request, int result) {
        if (request != VPN_PERMISSION) return;
        permissionPending = false;
        if (result == Activity.RESULT_OK) launch();
        else { VpnActivityLog.add("PERMISSION_DENIED", "VPN consent denied"); message("VPN permission denied"); }
    }

    private void launch() {
        activity.startForegroundService(new Intent(activity, LocalVpnService.class).setAction("start"));
    }

    private void message(String text) {
        Toast.makeText(activity, text, Toast.LENGTH_SHORT).show();
    }
}
