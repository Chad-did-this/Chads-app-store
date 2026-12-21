package com.sets.minikeyboard2;

import android.content.ComponentName;
import android.content.Context;
import android.content.SharedPreferences;
import android.content.res.Configuration;
import android.database.ContentObserver;
import android.graphics.Color;
import android.inputmethodservice.InputMethodService;
import android.os.Handler;
import android.os.Looper;
import android.provider.Settings;
import android.util.Log;
import android.view.Gravity;
import android.view.View;
import android.view.inputmethod.EditorInfo;
import android.view.inputmethod.InputMethodInfo;
import android.view.inputmethod.InputMethodManager;
import android.widget.FrameLayout;
import android.widget.TextView;
import android.widget.Toast;

public class MiniKeyboardService extends InputMethodService {

    private static final String GBOARD_PACKAGE = "com.google.android.inputmethod.latin";
    private static final String TAG = "MiniKeyboard";
    private final Handler handler = new Handler(Looper.getMainLooper());
    private CubeOverlay overlay;
    private KeyboardPreferences preferences;
    private FrameLayout recoveryView;
    private TextView recoveryButton;
    private boolean inputViewActive;
    private boolean destroyed;

    private final ContentObserver keyboardObserver = new ContentObserver(handler) {
        @Override
        public void onChange(boolean selfChange) {
            syncOverlay();
        }
    };

    private final SharedPreferences.OnSharedPreferenceChangeListener settingsListener =
            (settings, key) -> {
                if (destroyed || overlay == null || KeyboardPreferences.X.equals(key)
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

    @Override
    public void onCreate() {
        super.onCreate();
        preferences = new KeyboardPreferences(this);
        overlay = new CubeOverlay(this, preferences, () -> openGboard("cube tap"),
                this::dismissCube, this::recoverOverlay);

        preferences.addListener(settingsListener);
        getContentResolver().registerContentObserver(
                Settings.Secure.getUriFor(Settings.Secure.DEFAULT_INPUT_METHOD),
                false, keyboardObserver);

        handler.post(this::syncOverlay);
    }

    @Override
    public boolean onEvaluateFullscreenMode() {
        return false;
    }

    @Override
    public View onCreateInputView() {
        recoveryView = new FrameLayout(this);
        recoveryButton = new TextView(this);
        recoveryButton.setText(R.string.switch_keyboard);
        recoveryButton.setTextColor(Color.LTGRAY);
        recoveryButton.setTextSize(14);
        recoveryButton.setGravity(Gravity.CENTER);
        recoveryButton.setOnClickListener(view -> openGboard("recovery button"));
        recoveryView.addView(recoveryButton, new FrameLayout.LayoutParams(-1, dp(48)));
        syncOverlay();
        return recoveryView;
    }

    @Override
    public void onStartInput(EditorInfo info, boolean restarting) {
        super.onStartInput(info, restarting);
        syncOverlay();
    }

    @Override
    public void onStartInputView(EditorInfo info, boolean restarting) {
        super.onStartInputView(info, restarting);
        inputViewActive = true;
        syncOverlay();
    }

    @Override
    public void onFinishInputView(boolean finishingInput) {
        inputViewActive = false;
        super.onFinishInputView(finishingInput);
        syncOverlay();
    }

    @Override
    public void onFinishInput() {
        inputViewActive = false;
        super.onFinishInput();
        syncOverlay();
    }

    @Override
    public void onWindowHidden() {
        inputViewActive = false;
        super.onWindowHidden();
        syncOverlay();
    }

    @Override
    public void onConfigurationChanged(Configuration configuration) {
        super.onConfigurationChanged(configuration);
        if (overlay != null) {
            overlay.onConfigurationChanged();
            syncOverlay();
        }
    }

    @Override
    public void onDestroy() {
        destroyed = true;
        handler.removeCallbacksAndMessages(null);
        getContentResolver().unregisterContentObserver(keyboardObserver);

        if (preferences != null) {
            preferences.removeListener(settingsListener);
        }

        if (overlay != null) {
            overlay.hide();
        }

        super.onDestroy();
    }

    private boolean isSelectedKeyboard() {
        String selected = Settings.Secure.getString(getContentResolver(),
                Settings.Secure.DEFAULT_INPUT_METHOD);
        ComponentName component = selected == null ? null
                : ComponentName.unflattenFromString(selected);

        return new ComponentName(this, MiniKeyboardService.class).equals(component);
    }

    private void syncOverlay() {
        if (destroyed || overlay == null) {
            return;
        }

        boolean selected = isSelectedKeyboard();
        boolean shouldShow = CubeVisibility.shouldShow(selected && !preferences.isWisprMode(),
                Settings.canDrawOverlays(this),
                preferences.isEnabled(), preferences.staysVisible(), inputViewActive);
        boolean displayed = false;

        if (shouldShow) {
            displayed = overlay.show();
        } else {
            overlay.hide();
        }

        updateRecoveryView(selected && !displayed);
    }

    private void recoverOverlay() {
        updateRecoveryView(isSelectedKeyboard());

        if (!destroyed) {
            handler.postDelayed(this::syncOverlay, 300);
        }
    }

    private void updateRecoveryView(boolean visible) {
        if (recoveryView == null || recoveryButton == null) {
            return;
        }

        recoveryButton.setVisibility(visible ? View.VISIBLE : View.GONE);
        recoveryView.setBackgroundColor(visible ? Color.rgb(25, 25, 25) : Color.TRANSPARENT);
    }

    private void dismissCube() {
        preferences.setEnabled(false);
        syncOverlay();
        openGboard("cube dismissed");
    }

    private void openGboard(String reason) {
        if (!isSelectedKeyboard()) {
            syncOverlay();
            return;
        }

        InputMethodManager manager = (InputMethodManager) getSystemService(Context.INPUT_METHOD_SERVICE);
        if (manager == null) {
            return;
        }

        for (InputMethodInfo method : manager.getEnabledInputMethodList()) {
            if (GBOARD_PACKAGE.equals(method.getPackageName())) {
                try {
                    Log.i(TAG, "Explicit Gboard switch requested: " + reason);
                    switchInputMethod(method.getId());
                    return;
                } catch (RuntimeException exception) {
                    Log.w(TAG, "Unable to switch keyboard", exception);
                    break;
                }
            }
        }

        Toast.makeText(this, R.string.choose_gboard, Toast.LENGTH_SHORT).show();
        manager.showInputMethodPicker();
    }

    private int dp(int value) {
        return Math.round(value * getResources().getDisplayMetrics().density);
    }
}
