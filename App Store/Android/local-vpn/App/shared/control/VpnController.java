package com.chads.localvpn.core.control;

import android.app.Activity;
import android.content.Intent;
import android.net.VpnService;
import android.os.Bundle;
import android.widget.Toast;
import com.chads.localvpn.data.VpnActivityLog;
import com.chads.localvpn.data.SavedVpnSettings;
import com.chads.localvpn.data.VpnOperatingMode;
import com.chads.localvpn.vpn.lifecycle.VpnRuntimeStatus;
import com.chads.localvpn.vpn.LocalVpnService;

public final class VpnController {

    private static final int VPN_PERMISSION_REQUEST_CODE = 10;
    private static final String SAVED_PERMISSION_REQUEST_PENDING = "vpn_permission_request_pending";
    private static final String SAVED_PERMISSION_REQUEST_CANCELLED = "vpn_permission_request_cancelled";
    private final Activity hostActivity;
    private final SavedVpnSettings savedVpnSettings;
    private boolean isVpnPermissionRequestPending;
    private boolean isVpnPermissionRequestCancelled;

    public VpnController(Activity hostActivity, SavedVpnSettings savedVpnSettings) {

        this.hostActivity = hostActivity;
        this.savedVpnSettings = savedVpnSettings;
    }

    public void restorePermissionRequestState(Bundle savedActivityState) {

        if (savedActivityState == null) {

            return;
        }

        isVpnPermissionRequestPending = savedActivityState.getBoolean(SAVED_PERMISSION_REQUEST_PENDING);
        isVpnPermissionRequestCancelled = isVpnPermissionRequestPending
            && savedActivityState.getBoolean(SAVED_PERMISSION_REQUEST_CANCELLED);
    }

    public void savePermissionRequestState(Bundle activityState) {

        activityState.putBoolean(SAVED_PERMISSION_REQUEST_PENDING, isVpnPermissionRequestPending);
        activityState.putBoolean(SAVED_PERMISSION_REQUEST_CANCELLED, isVpnPermissionRequestCancelled);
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

        try {

            Intent vpnPermissionRequest = VpnService.prepare(hostActivity);

            if (vpnPermissionRequest != null) {

                isVpnPermissionRequestPending = true;
                isVpnPermissionRequestCancelled = false;

                hostActivity.startActivityForResult(vpnPermissionRequest, VPN_PERMISSION_REQUEST_CODE);

            } else {

                launchVpnForegroundService();
            }

        } catch (RuntimeException permissionRequestFailure) {

            clearVpnPermissionRequest();
            reportControlFailure("VPN permission request failed", permissionRequestFailure);
        }
    }

    public void requestVpnStop() {

        if (isVpnPermissionRequestPending) {

            isVpnPermissionRequestCancelled = true;
        }

        try {

            hostActivity.startService(new Intent(hostActivity, LocalVpnService.class)
                .setAction(LocalVpnService.STOP_VPN_SERVICE_ACTION));

        } catch (RuntimeException stopFailure) {

            reportControlFailure("VPN stop request failed", stopFailure);
        }
    }

    public void handleVpnPermissionResult(int vpnPermissionRequest, int permissionResultCode) {

        if (vpnPermissionRequest != VPN_PERMISSION_REQUEST_CODE || !isVpnPermissionRequestPending) {

            return;
        }

        boolean wasPermissionRequestCancelled = isVpnPermissionRequestCancelled;

        clearVpnPermissionRequest();

        if (wasPermissionRequestCancelled) {

            return;
        }

        if (permissionResultCode != Activity.RESULT_OK) {

            VpnActivityLog.recordActivityLogEvent("PERMISSION_DENIED", "VPN consent denied");
            showUserMessage("VPN permission denied");

            return;
        }

        if (!VpnRuntimeStatus.canStartNewVpnSession()) {

            showUserMessage("Wait for the current VPN session to stop");

            return;
        }

        if (isSavedOperatingModeValid() && hasRequiredAppFirewallSelection()) {

            launchVpnForegroundService();
        }
    }

    private void launchVpnForegroundService() {

        try {

            if (VpnService.prepare(hostActivity) != null) {

                showUserMessage("VPN permission is no longer available");

                return;
            }

            hostActivity.startForegroundService(new Intent(hostActivity, LocalVpnService.class)
                .setAction(LocalVpnService.START_VPN_SERVICE_ACTION));

        } catch (RuntimeException launchFailure) {

            reportControlFailure("VPN start request failed", launchFailure);
        }
    }

    private void clearVpnPermissionRequest() {

        isVpnPermissionRequestPending = false;
        isVpnPermissionRequestCancelled = false;
    }

    private void reportControlFailure(String message, RuntimeException failure) {

        VpnActivityLog.recordActivityLogEvent("ERROR", message + ": " + failure.getClass().getSimpleName());
        showUserMessage(message);
    }

    private void showUserMessage(String messageText) {

        Toast.makeText(hostActivity, messageText, Toast.LENGTH_SHORT).show();
    }
}
