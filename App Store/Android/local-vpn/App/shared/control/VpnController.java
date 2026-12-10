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
    private boolean isVpnPermissionRequestPending;

    public VpnController(Activity activity, SavedVpnSettings settings) {
        this.activity = activity;
        this.settings = settings;
    }

    public void selectMode(String mode) {
        settings.saveVpnSettings(mode, settings.getSavedDomainBlockingRules(), settings.getSavedDnsResolverAddress(), settings.getSavedBlockedApplicationPackages());
    }

    public void start() {
        if (isVpnPermissionRequestPending || !VpnRuntimeStatus.canStart()) {
            showUserMessage("Wait for the current VPN session to stop");
            return;
        }

        try {
            VpnOperatingMode.parse(settings.getSavedOperatingMode());
        } catch (IllegalArgumentException invalidMode) {
            showUserMessage(invalidMode.getMessage());
            return;
        }

        if (settings.getSavedOperatingMode().equals("firewall") && settings.getSavedBlockedApplicationPackages().isEmpty()) {
            showUserMessage("Choose apps in App Firewall first");
            return;
        }

        Intent permissionRequest = VpnService.prepare(activity);
        if (permissionRequest != null) {
            isVpnPermissionRequestPending = true;
            activity.startActivityForResult(permissionRequest, VPN_PERMISSION);
        }
        else {
            launchVpnForegroundService();
        }
    }

    public void stop() {
        activity.startService(new Intent(activity, LocalVpnService.class).setAction("stop"));
    }

    public void permissionResult(int permissionRequest, int permissionResultCode) {
        if (permissionRequest != VPN_PERMISSION) {
            return;
        }
        isVpnPermissionRequestPending = false;
        if (permissionResultCode == Activity.RESULT_OK) {
            launchVpnForegroundService();
        } else {
            VpnActivityLog.add("PERMISSION_DENIED", "VPN consent denied");
            showUserMessage("VPN permission denied");
        }
    }

    private void launchVpnForegroundService() {
        activity.startForegroundService(new Intent(activity, LocalVpnService.class).setAction("start"));
    }

    private void showUserMessage(String messageText) {
        Toast.makeText(activity, messageText, Toast.LENGTH_SHORT).show();
    }
}
