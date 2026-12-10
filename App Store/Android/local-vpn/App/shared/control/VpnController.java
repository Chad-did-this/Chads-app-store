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

    private static final int VPN_PERMISSION_REQUEST_CODE = 10;
    private final Activity hostActivity;
    private final SavedVpnSettings savedVpnSettings;
    private boolean isVpnPermissionRequestPending;

    public VpnController(Activity hostActivity, SavedVpnSettings savedVpnSettings) {

        this.hostActivity = hostActivity;
        this.savedVpnSettings = savedVpnSettings;
    }

    public void saveSelectedOperatingMode(String selectedOperatingMode) {

        savedVpnSettings.saveVpnSettings(
            selectedOperatingMode,
            savedVpnSettings.getSavedDomainBlockingRules(),
            savedVpnSettings.getSavedDnsResolverAddress(),
            savedVpnSettings.getSavedBlockedApplicationPackages());
    }

    public void requestVpnStart() {

        if (isVpnPermissionRequestPending || !VpnRuntimeStatus.canStartNewVpnSession()) {

            showUserMessage("Wait for the current VPN session to stop");

            return;
        }

        if (!isSavedOperatingModeValid()) {
            return;
        }

        if (!hasRequiredAppFirewallSelection()) {
            return;
        }

        requestVpnPermissionOrStartService();
    }

    private boolean isSavedOperatingModeValid() {

        try {

            VpnOperatingMode.parseSavedOperatingMode(savedVpnSettings.getSavedOperatingMode());

            return true;

        } catch (IllegalArgumentException invalidMode) {

            showUserMessage(invalidMode.getMessage());

            return false;
        }
    }

    private boolean hasRequiredAppFirewallSelection() {

        if (savedVpnSettings.getSavedOperatingMode().equals(VpnOperatingMode.FIREWALL.savedModeValue)
                && savedVpnSettings.getSavedBlockedApplicationPackages().isEmpty()) {

            showUserMessage("Choose apps in App Firewall first");

            return false;
        }

        return true;
    }

    private void requestVpnPermissionOrStartService() {

        Intent vpnPermissionRequest = VpnService.prepare(hostActivity);

        if (vpnPermissionRequest != null) {

            isVpnPermissionRequestPending = true;

            hostActivity.startActivityForResult(vpnPermissionRequest, VPN_PERMISSION_REQUEST_CODE);

        } else {

            launchVpnForegroundService();
        }
    }

    public void requestVpnStop() {

        hostActivity.startService(new Intent(hostActivity, LocalVpnService.class).setAction(LocalVpnService.STOP_VPN_SERVICE_ACTION));
    }

    public void handleVpnPermissionResult(int vpnPermissionRequest, int permissionResultCode) {

        if (vpnPermissionRequest != VPN_PERMISSION_REQUEST_CODE) {
            return;
        }
        isVpnPermissionRequestPending = false;
        if (permissionResultCode == Activity.RESULT_OK) {
            launchVpnForegroundService();
        } else {
            VpnActivityLog.recordActivityLogEvent("PERMISSION_DENIED", "VPN consent denied");
            showUserMessage("VPN permission denied");
        }
    }

    private void launchVpnForegroundService() {

        hostActivity.startForegroundService(new Intent(hostActivity, LocalVpnService.class).setAction(LocalVpnService.START_VPN_SERVICE_ACTION));
    }

    private void showUserMessage(String messageText) {

        Toast.makeText(hostActivity, messageText, Toast.LENGTH_SHORT).show();
    }
}
