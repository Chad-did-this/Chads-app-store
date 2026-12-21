package com.sets.minikeyboard2;

import android.accessibilityservice.AccessibilityService;
import android.app.KeyguardManager;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.res.Configuration;
import android.os.Handler;
import android.os.Looper;
import android.os.PowerManager;
import android.os.SystemClock;
import android.provider.Settings;
import android.view.accessibility.AccessibilityEvent;
import android.widget.Toast;

public final class WisprControlService extends AccessibilityService {

    private static boolean connected;
    private static String lastReport;
    private final Handler handler = new Handler(Looper.getMainLooper());
    private KeyboardPreferences preferences;
    private CubeOverlay overlay;
    private long lastPress;

    private final Runnable visibilityCheck = new Runnable() {
        @Override
        public void run() {
            if (overlay == null) {
                return;
            }

            syncOverlay();
            handler.postDelayed(this, 1500);
        }
    };

    private final SharedPreferences.OnSharedPreferenceChangeListener settingsListener =
            (settings, key) -> {
                if (overlay == null || KeyboardPreferences.X.equals(key)
                        || KeyboardPreferences.Y.equals(key)) {
                    return;
                }

                if (KeyboardPreferences.SIZE.equals(key)
                        || KeyboardPreferences.OPACITY.equals(key)
                        || KeyboardPreferences.ANIMATED.equals(key)) {
                    overlay.updateAppearance();
                } else if (KeyboardPreferences.POSITION_RESET.equals(key)) {
                    overlay.resetPosition();
                }

                syncOverlay();
            };

    static boolean isConnected() {
        return connected;
    }

    static String lastReport() {
        return lastReport;
    }

    @Override
    protected void onServiceConnected() {
        super.onServiceConnected();
        releaseOverlay();
        preferences = new KeyboardPreferences(this);
        overlay = new CubeOverlay(this, preferences, this::pressWispr,
                () -> preferences.setEnabled(false), this::retryOverlay);
        preferences.addListener(settingsListener);
        connected = true;
        preferences.requestRefresh();
        handler.post(visibilityCheck);
    }

    private boolean canShow() {
        PowerManager power = (PowerManager) getSystemService(Context.POWER_SERVICE);
        KeyguardManager keyguard = (KeyguardManager) getSystemService(Context.KEYGUARD_SERVICE);

        return connected && preferences != null && preferences.isWisprMode()
                && preferences.isEnabled() && Settings.canDrawOverlays(this)
                && power != null && power.isInteractive()
                && keyguard != null && !keyguard.isKeyguardLocked();
    }

    private void syncOverlay() {
        if (overlay == null) {
            return;
        }

        if (canShow()) {
            overlay.show();
        } else {
            overlay.hide();
        }
    }

    private void retryOverlay() {
        handler.removeCallbacks(visibilityCheck);
        handler.postDelayed(visibilityCheck, 1500);
    }

    private void pressWispr() {
        if (!canShow()) {
            return;
        }

        long now = SystemClock.uptimeMillis();
        if (now - lastPress < 450) {
            return;
        }

        lastPress = now;

        WisprControls.Report report;
        try {
            report = WisprControls.press(getWindows());
        } catch (RuntimeException exception) {
            report = new WisprControls.Report();
            report.result = WisprControls.Result.REJECTED;
        }

        lastReport = report.summary();
        preferences.requestRefresh();

        int message;
        switch (report.result) {
            case SENT:
                message = report.sent == WisprControlMatcher.Control.START
                        ? R.string.wispr_start_sent : R.string.wispr_finish_sent;
                break;
            case NO_WINDOW:
                message = R.string.wispr_window_missing;
                break;
            case NO_KEYBOARD:
                message = R.string.wispr_keyboard_missing;
                break;
            case AMBIGUOUS:
                message = R.string.wispr_ambiguous;
                break;
            case REJECTED:
                message = R.string.wispr_click_failed;
                break;
            default:
                message = R.string.wispr_control_missing;
        }

        Toast.makeText(this, message, Toast.LENGTH_LONG).show();
    }

    @Override
    public void onAccessibilityEvent(AccessibilityEvent event) {
    }

    @Override
    public void onInterrupt() {
    }

    @Override
    public void onConfigurationChanged(Configuration configuration) {
        super.onConfigurationChanged(configuration);
        if (overlay != null) {
            overlay.onConfigurationChanged();
            syncOverlay();
        }
    }

    private void releaseOverlay() {
        connected = false;
        handler.removeCallbacksAndMessages(null);

        if (overlay != null) {
            overlay.hide();
            overlay = null;
        }

        if (preferences != null) {
            preferences.removeListener(settingsListener);
            preferences.requestRefresh();
            preferences = null;
        }
    }

    @Override
    public boolean onUnbind(Intent intent) {
        releaseOverlay();
        return super.onUnbind(intent);
    }

    @Override
    public void onDestroy() {
        releaseOverlay();
        super.onDestroy();
    }
}
