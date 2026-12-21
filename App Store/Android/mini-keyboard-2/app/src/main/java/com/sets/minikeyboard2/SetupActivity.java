package com.sets.minikeyboard2;

import android.app.Activity;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.database.ContentObserver;
import android.graphics.Color;
import android.graphics.BitmapFactory;
import android.net.Uri;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.provider.Settings;
import android.view.Gravity;
import android.view.inputmethod.InputMethodManager;
import android.widget.Button;
import android.widget.EditText;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.SeekBar;
import android.widget.Switch;
import android.widget.TextView;

public class SetupActivity extends Activity {

    private KeyboardPreferences preferences;
    private TextView overlayStatus;
    private FlameImageView preview;
    private Button enableCube;
    private final Handler handler = new Handler(Looper.getMainLooper());

    private final ContentObserver keyboardObserver = new ContentObserver(handler) {
        @Override
        public void onChange(boolean selfChange) {
            refreshStatus();
        }
    };

    private final SharedPreferences.OnSharedPreferenceChangeListener settingsListener =
            (settings, key) -> {
                if (KeyboardPreferences.ENABLED.equals(key)) {
                    refreshStatus();
                }
                if (KeyboardPreferences.ANIMATED.equals(key) && preview != null) {
                    preview.setAnimated(preferences.isAnimated());
                }
            };

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        preferences = new KeyboardPreferences(this);

        LinearLayout page = new LinearLayout(this);
        page.setOrientation(LinearLayout.VERTICAL);
        page.setGravity(Gravity.CENTER_HORIZONTAL);
        page.setPadding(dp(24), dp(36), dp(24), dp(20));
        page.setBackgroundColor(Color.rgb(15, 13, 17));

        preview = new FlameImageView(this,
                BitmapFactory.decodeResource(getResources(), R.drawable.cube_overlay));
        preview.setScaleType(ImageView.ScaleType.FIT_CENTER);
        preview.setAnimated(preferences.isAnimated());
        preview.setContentDescription(getString(R.string.preview_sword));
        preview.setOnClickListener(view -> preview.playSlash(() -> {}));
        page.addView(preview, new LinearLayout.LayoutParams(dp(150), dp(150)));

        TextView title = new TextView(this);
        title.setText(R.string.app_name);
        title.setTextSize(26);
        title.setTextColor(Color.WHITE);
        title.setGravity(Gravity.CENTER);
        page.addView(title);

        overlayStatus = new TextView(this);
        overlayStatus.setTextColor(Color.LTGRAY);
        overlayStatus.setTextSize(14);
        overlayStatus.setGravity(Gravity.CENTER);
        overlayStatus.setPadding(0, dp(8), 0, dp(24));
        page.addView(overlayStatus);

        enableCube = new Button(this);
        enableCube.setOnClickListener(view -> toggleCube());
        page.addView(enableCube, new LinearLayout.LayoutParams(-1, -2));

        Button enableKeyboard = new Button(this);
        enableKeyboard.setText(R.string.enable_keyboard);
        enableKeyboard.setOnClickListener(view ->
                startActivity(new Intent(Settings.ACTION_INPUT_METHOD_SETTINGS)));
        page.addView(enableKeyboard, new LinearLayout.LayoutParams(-1, -2));

        Button chooseKeyboard = new Button(this);
        chooseKeyboard.setText(R.string.choose_keyboard);
        chooseKeyboard.setOnClickListener(view -> showKeyboardPicker());
        page.addView(chooseKeyboard, new LinearLayout.LayoutParams(-1, -2));

        addSettings(page);

        EditText test = new EditText(this);
        test.setHint(R.string.test_cube);
        test.setHintTextColor(Color.GRAY);
        test.setTextColor(Color.WHITE);
        test.setInputType(android.text.InputType.TYPE_CLASS_TEXT);
        page.addView(test, new LinearLayout.LayoutParams(-1, -2));

        page.setFocusableInTouchMode(true);
        page.requestFocus();

        ScrollView scroll = new ScrollView(this);
        scroll.setFillViewport(true);
        scroll.setBackgroundColor(Color.rgb(15, 13, 17));
        scroll.addView(page);
        setContentView(scroll);
    }

    @Override
    protected void onStart() {
        super.onStart();
        if (preview != null) preview.setAnimated(preferences.isAnimated());
        preferences.addListener(settingsListener);
        getContentResolver().registerContentObserver(
                Settings.Secure.getUriFor(Settings.Secure.DEFAULT_INPUT_METHOD),
                false, keyboardObserver);
    }

    @Override
    protected void onResume() {
        super.onResume();
        refreshStatus();
        preferences.requestRefresh();
    }

    @Override
    protected void onStop() {
        if (preview != null) preview.setAnimated(false);
        preferences.removeListener(settingsListener);
        getContentResolver().unregisterContentObserver(keyboardObserver);
        super.onStop();
    }

    private void toggleCube() {
        if (!Settings.canDrawOverlays(this)) {
            preferences.setEnabled(true);
            startActivity(new Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                    Uri.parse("package:" + getPackageName())));
            return;
        }

        preferences.setEnabled(!preferences.isEnabled());
        refreshStatus();
    }

    private boolean isMiniKeyboardSelected() {
        String selected = Settings.Secure.getString(getContentResolver(),
                Settings.Secure.DEFAULT_INPUT_METHOD);
        ComponentName component = selected == null ? null
                : ComponentName.unflattenFromString(selected);
        return new ComponentName(this, MiniKeyboardService.class).equals(component);
    }

    private void refreshStatus() {
        if (overlayStatus == null || enableCube == null) {
            return;
        }

        if (!Settings.canDrawOverlays(this)) {
            overlayStatus.setText(R.string.permission_required);
            enableCube.setText(R.string.grant_permission);
        } else if (!preferences.isEnabled()) {
            overlayStatus.setText(R.string.cube_disabled);
            enableCube.setText(R.string.enable_cube);
        } else {
            overlayStatus.setText(isMiniKeyboardSelected()
                    ? R.string.cube_active : R.string.cube_ready);
            enableCube.setText(R.string.disable_cube);
        }
    }

    private void addSettings(LinearLayout page) {
        TextView heading = new TextView(this);
        heading.setText(R.string.cube_settings);
        heading.setTextColor(Color.WHITE);
        heading.setTextSize(20);
        heading.setPadding(0, dp(20), 0, dp(8));
        page.addView(heading);

        Switch persistent = new Switch(this);
        persistent.setText(R.string.stay_floating);
        persistent.setTextColor(Color.WHITE);
        persistent.setChecked(preferences.staysVisible());
        persistent.setPadding(0, dp(12), 0, dp(12));
        persistent.setOnCheckedChangeListener((button, checked) ->
                preferences.setStaysVisible(checked));
        page.addView(persistent, new LinearLayout.LayoutParams(-1, -2));

        Switch animated = new Switch(this);
        animated.setText(R.string.animate_cube);
        animated.setTextColor(Color.WHITE);
        animated.setChecked(preferences.isAnimated());
        animated.setPadding(0, dp(12), 0, dp(12));
        animated.setOnCheckedChangeListener((button, checked) ->
                preferences.setAnimated(checked));
        page.addView(animated, new LinearLayout.LayoutParams(-1, -2));

        addSlider(page, R.string.cube_size, R.string.size_value, 40, 120,
                preferences.getSize(), preferences::setSize);
        addSlider(page, R.string.cube_opacity, R.string.opacity_value, 20, 100,
                preferences.getOpacity(), preferences::setOpacity);

        Button reset = new Button(this);
        reset.setText(R.string.reset_position);
        reset.setOnClickListener(view -> preferences.resetPosition());
        page.addView(reset, new LinearLayout.LayoutParams(-1, -2));
    }

    private interface SettingChange {
        void apply(int value);
    }

    private void addSlider(LinearLayout page, int name, int format, int minimum,
                           int maximum, int initial, SettingChange change) {
        TextView label = new TextView(this);
        label.setTextColor(Color.WHITE);
        label.setTextSize(15);
        label.setPadding(0, dp(14), 0, dp(4));
        label.setText(getString(format, initial));
        page.addView(label);

        SeekBar slider = new SeekBar(this);
        slider.setMax(maximum - minimum);
        slider.setProgress(initial - minimum);
        slider.setContentDescription(getString(name));
        slider.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            private boolean tracking;

            @Override
            public void onProgressChanged(SeekBar bar, int progress, boolean fromUser) {
                int value = minimum + progress;
                label.setText(getString(format, value));

                if (fromUser && !tracking) {
                    change.apply(value);
                }
            }

            @Override
            public void onStartTrackingTouch(SeekBar bar) {
                tracking = true;
            }

            @Override
            public void onStopTrackingTouch(SeekBar bar) {
                tracking = false;
                change.apply(minimum + bar.getProgress());
            }
        });
        page.addView(slider, new LinearLayout.LayoutParams(-1, -2));
    }

    private void showKeyboardPicker() {
        InputMethodManager manager = (InputMethodManager) getSystemService(Context.INPUT_METHOD_SERVICE);
        if (manager != null) {
            manager.showInputMethodPicker();
        }
    }

    private int dp(int value) {
        return Math.round(value * getResources().getDisplayMetrics().density);
    }
}
