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
    private final Activity hostActivity;
    private final SavedVpnSettings savedVpnSettings;
    private static final String SAVED_CONSENT_REQUEST_STATE = "vpnConsentRequestState";
    private final VpnConsentRequestState consentRequestState;

    public VpnController(Activity hostActivity, SavedVpnSettings savedVpnSettings) {

        this(hostActivity, savedVpnSettings, null);
    }

    public VpnController(Activity hostActivity, SavedVpnSettings savedVpnSettings,
            Bundle savedActivityState) {

        this.hostActivity = hostActivity;
        this.savedVpnSettings = savedVpnSettings;

        int savedRequestState = savedActivityState == null
            ? VpnConsentRequestState.NO_REQUEST
            : savedActivityState.getInt(SAVED_CONSENT_REQUEST_STATE, VpnConsentRequestState.NO_REQUEST);

        consentRequestState = new VpnConsentRequestState(savedRequestState);
    }

    public void saveConsentRequestState(Bundle activityState) {

        activityState.putInt(SAVED_CONSENT_REQUEST_STATE, consentRequestState.getSavedRequestState());
    }

    public void saveSelectedOperatingMode(String selectedOperatingMode) {

        savedVpnSettings.saveVpnSettings(
            selectedOperatingMode,
            savedVpnSettings.getSavedDomainBlockingRules(),
            savedVpnSettings.getSavedDnsResolverAddress(),
            savedVpnSettings.getSavedBlockedApplicationPackages());
    }

    public void requestVpnStart() {

        if (consentRequestState.hasOutstandingRequest() || !VpnRuntimeStatus.canStartNewVpnSession()) {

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

                consentRequestState.beginRequest();

                hostActivity.startActivityForResult(vpnPermissionRequest, VPN_PERMISSION_REQUEST_CODE);

            } else {

                launchVpnForegroundService();
            }

        } catch (RuntimeException permissionFailure) {

            consentRequestState.finishRequest();

            reportControlFailure("PERMISSION_REQUEST_FAILED", "Unable to request VPN permission", permissionFailure);
        }
    }

    public void requestVpnStop() {

        consentRequestState.cancelRequest();

        try {

            hostActivity.startService(new Intent(hostActivity, LocalVpnService.class).setAction(LocalVpnService.STOP_VPN_SERVICE_ACTION));

        } catch (RuntimeException stopFailure) {

            reportControlFailure("VPN_STOP_REQUEST_FAILED", "Unable to request VPN stop", stopFailure);
        }
    }

    public void handleVpnPermissionResult(int vpnPermissionRequest, int permissionResultCode) {

        if (vpnPermissionRequest != VPN_PERMISSION_REQUEST_CODE || !consentRequestState.finishRequest()) {
            return;
        }

        if (permissionResultCode != Activity.RESULT_OK) {

            VpnActivityLog.recordActivityLogEvent("PERMISSION_DENIED", "VPN consent denied");
            showUserMessage("VPN permission denied");

            return;
        }

        if (!VpnRuntimeStatus.canStartNewVpnSession() || !isSavedOperatingModeValid()
                || !hasRequiredAppFirewallSelection()) {
            return;
        }

        try {

            if (VpnService.prepare(hostActivity) != null) {

                showUserMessage("VPN permission is no longer available");

                return;
            }

            launchVpnForegroundService();

        } catch (RuntimeException permissionFailure) {

            reportControlFailure("PERMISSION_CHECK_FAILED", "Unable to verify VPN permission", permissionFailure);
        }
    }

    private void launchVpnForegroundService() {

        try {

            hostActivity.startForegroundService(new Intent(hostActivity, LocalVpnService.class).setAction(LocalVpnService.START_VPN_SERVICE_ACTION));

        } catch (RuntimeException launchFailure) {

            reportControlFailure("VPN_START_REQUEST_FAILED", "Unable to start VPN service", launchFailure);
        }
    }

    private void reportControlFailure(String eventName, String userMessage, RuntimeException failure) {

        VpnActivityLog.recordActivityLogEvent(eventName, userMessage + ": " + failure.getClass().getSimpleName());
        showUserMessage(userMessage);
    }

    private void showUserMessage(String messageText) {

        Toast.makeText(hostActivity, messageText, Toast.LENGTH_SHORT).show();
    }
}
