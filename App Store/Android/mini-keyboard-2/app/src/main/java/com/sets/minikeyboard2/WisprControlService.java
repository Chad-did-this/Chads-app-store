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
import android.view.accessibility.AccessibilityEvent;

public final class WisprControlService extends AccessibilityService {

    private static boolean connected;
    private static int lastStatus;
    private final Handler handler = new Handler(Looper.getMainLooper());
    private KeyboardPreferences preferences;
    private WisprSkinOverlay skin;

    private final Runnable visibilityCheck = new Runnable() {
        @Override
        public void run() {
            if (skin == null) {
                return;
            }

            updateSkin();
            handler.postDelayed(this, canShow() ? 300 : 1500);
        }
    };

    private final SharedPreferences.OnSharedPreferenceChangeListener settingsListener =
            (settings, key) -> {
                if (KeyboardPreferences.REFRESH.equals(key)) {
                    return;
                }

                scheduleUpdate();
            };

    static boolean isConnected() {
        return connected;
    }

    static int lastStatus() {
        return lastStatus;
    }

    @Override
    protected void onServiceConnected() {
        super.onServiceConnected();
        releaseSkin();
        preferences = new KeyboardPreferences(this);
        skin = new WisprSkinOverlay(this);
        preferences.addListener(settingsListener);
        connected = true;
        preferences.requestRefresh();
        scheduleUpdate();
    }

    private boolean canShow() {
        PowerManager power = (PowerManager) getSystemService(Context.POWER_SERVICE);
        KeyguardManager keyguard = (KeyguardManager) getSystemService(Context.KEYGUARD_SERVICE);

        return connected && preferences != null && preferences.isWisprMode()
                && preferences.isEnabled() && power != null && power.isInteractive()
                && keyguard != null && !keyguard.isKeyguardLocked();
    }

    private void scheduleUpdate() {
        handler.removeCallbacks(visibilityCheck);
        if (skin != null) {
            handler.post(visibilityCheck);
        }
    }

    private void updateSkin() {
        if (!canShow()) {
            skin.hide();
            setStatus(R.string.wispr_skin_paused);
            return;
        }

        WisprWindowLocator.Result located;
        try {
            located = WisprWindowLocator.locate(getWindows());
        } catch (RuntimeException exception) {
            skin.hide();
            setStatus(R.string.wispr_window_missing);
            return;
        }

        WisprSkinPlacement.Box screen;
        try {
            screen = skin.availableArea(located.keyboard);
        } catch (RuntimeException exception) {
            skin.hide();
            setStatus(R.string.wispr_skin_error);
            return;
        }
        WisprSkinPlacement.Box anchor = located.wisprBox();
        int size = skin.dp(preferences.getSize());
        int minimum = skin.dp(36);
        int gap = skin.dp(10);
        WisprSkinPlacement.Box placement;

        if (preferences.isManualSkin()) {
            if (!located.keyboardVisible && !located.hasBounds()) {
                skin.hide();
                setStatus(R.string.wispr_waiting_keyboard);
                return;
            }

            placement = WisprSkinPlacement.manual(screen, anchor,
                    preferences.isSkinOnRight(), preferences.getSkinHeight(),
                    skin.dp(preferences.getSkinInset()), size, minimum, gap);
        } else {
            if (anchor == null) {
                skin.hide();
                setStatus(R.string.wispr_window_missing);
                return;
            }

            placement = WisprSkinPlacement.automatic(screen, anchor, size, minimum, gap);
        }

        if (placement == null) {
            skin.hide();
            setStatus(R.string.wispr_no_space);
            return;
        }

        if (skin.show(placement, preferences)) {
            setStatus(preferences.isManualSkin()
                    ? R.string.wispr_manual_active : R.string.wispr_skin_active);
        } else {
            setStatus(R.string.wispr_skin_error);
        }
    }

    private void setStatus(int status) {
        if (lastStatus != status) {
            lastStatus = status;
            if (preferences != null) {
                preferences.requestRefresh();
            }
        }
    }

    @Override
    public void onAccessibilityEvent(AccessibilityEvent event) {
        if (canShow()) {
            scheduleUpdate();
        }
    }

    @Override
    public void onInterrupt() {
        if (skin != null) {
            skin.hide();
        }
    }

    @Override
    public void onConfigurationChanged(Configuration configuration) {
        super.onConfigurationChanged(configuration);
        if (skin != null) {
            skin.hide();
            scheduleUpdate();
        }
    }

    private void releaseSkin() {
        connected = false;
        handler.removeCallbacksAndMessages(null);

        if (skin != null) {
            skin.hide();
            skin = null;
        }

        lastStatus = 0;
        if (preferences != null) {
            preferences.removeListener(settingsListener);
            preferences.requestRefresh();
            preferences = null;
        }
    }

    @Override
    public boolean onUnbind(Intent intent) {
        releaseSkin();
        return super.onUnbind(intent);
    }

    @Override
    public void onDestroy() {
        releaseSkin();
        super.onDestroy();
    }
}
