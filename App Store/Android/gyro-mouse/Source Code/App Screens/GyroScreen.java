package com.chad.gyromouse.screen;

import android.app.Activity;
import android.graphics.Color;
import android.os.Build;
import android.view.Gravity;
import android.view.MotionEvent;
import android.widget.*;
import com.chad.gyromouse.connection.BluetoothMouse;
import com.chad.gyromouse.motion.GyroAim;

public final class GyroScreen {
    private final Activity activity;
    private final BluetoothMouse mouse;
    private final GyroAim gyro;
    private final android.content.SharedPreferences settings;
    private TextView status, aimStatus, motionStatus;
    private Button discover, paired, disconnect, aimButton;
    private boolean aiming, previouslyConnected, userPaused;
    private double sensitivity, deadZone;
    private boolean top, invertX, invertY;

    public GyroScreen(Activity activity, BluetoothMouse mouse, Runnable start, Runnable stop,
                      Runnable discoverAction, Runnable choose) {
        this.activity = activity;
        this.mouse = mouse;
        gyro = new GyroAim(activity, mouse, message -> { if (motionStatus != null) motionStatus.setText(message); });
        settings = activity.getSharedPreferences("aim_settings", 0);
        sensitivity = settings.getInt("sensitivity", 900);
        deadZone = settings.getInt("dead_zone_v2", 3) / 1000.0;
        top = settings.getBoolean("top_v2", true);
        invertX = settings.getBoolean("invert_x", false);
        invertY = settings.getBoolean("invert_y", false);
        build(start, stop, discoverAction, choose);
        configure();
    }


    private int dp(int n) {
        return Math.round(n * activity.getResources().getDisplayMetrics().density);
    }


    private TextView label(String text, int size) {
        TextView view = new TextView(activity);
        view.setText(text);
        view.setTextSize(size);
        view.setTextColor(Color.WHITE);
        return view;
    }


    private Button button(String text, Runnable action) {
        Button view = new Button(activity);
        view.setText(text);
        view.setAllCaps(false);
        view.setOnClickListener(v -> action.run());
        return view;
    }


    private void row(LinearLayout root, Button... buttons) {
        LinearLayout line = new LinearLayout(activity);
        for (Button button : buttons) line.addView(button, new LinearLayout.LayoutParams(0, dp(54), 1));
        root.addView(line);
    }


    private void build(Runnable start, Runnable stop, Runnable discoverAction, Runnable choose) {
        ScrollView scroll = new ScrollView(activity);
        LinearLayout root = new LinearLayout(activity);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackgroundColor(Color.rgb(16, 20, 27));
        root.setPadding(dp(16), dp(12), dp(16), dp(12));
        if (Build.VERSION.SDK_INT >= 35) root.setOnApplyWindowInsetsListener((v, insets) -> {
            android.graphics.Insets bars = insets.getInsets(android.view.WindowInsets.Type.systemBars());
            v.setPadding(dp(16) + bars.left, dp(12) + bars.top, dp(16) + bars.right, dp(12) + bars.bottom);
            return insets;
        });
        scroll.addView(root);
        root.addView(label("Gyro Mouse", 26));
        status = label("", 14);
        root.addView(status);
        row(root, button("Start Bluetooth", start), button("Stop", stop));
        discover = button("Make discoverable", discoverAction);
        paired = button("Paired devices", choose);
        row(root, discover, paired);
        disconnect = button("Disconnect", () -> { pauseAim(); mouse.disconnect(); });
        root.addView(disconnect);

        aimStatus = label("Aim paused", 18);
        aimStatus.setGravity(Gravity.CENTER);
        root.addView(aimStatus);
        motionStatus = label("Motion sensor: waiting", 13);
        root.addView(motionStatus);
        root.addView(button("Test cursor movement", () -> {
            if (!mouse.connected()) { status.setText("Connect a Bluetooth device first."); return; }
            mouse.move(80, 0);
            new android.os.Handler(activity.getMainLooper()).postDelayed(() -> {
                status.setText("Cursor test: " + mouse.reportStatus());
            }, 400);
        }));

        root.addView(label("Motion sensor source", 16));
        Spinner sources = new Spinner(activity);
        int[] types = {-1, android.hardware.Sensor.TYPE_GYROSCOPE, android.hardware.Sensor.TYPE_GYROSCOPE_UNCALIBRATED,
                android.hardware.Sensor.TYPE_GAME_ROTATION_VECTOR, android.hardware.Sensor.TYPE_ROTATION_VECTOR,
                android.hardware.Sensor.TYPE_GRAVITY, android.hardware.Sensor.TYPE_ACCELEROMETER};
        String[] sourceNames = {"Automatic", "Gyroscope", "Raw gyroscope", "Game rotation", "Rotation vector", "Gravity (tilt only)", "Accelerometer (tilt only)"};
        sources.setAdapter(new ArrayAdapter<>(activity, android.R.layout.simple_spinner_dropdown_item, sourceNames));
        sources.setOnItemSelectedListener(new AdapterView.OnItemSelectedListener() {
            public void onItemSelected(AdapterView<?> parent, android.view.View view, int position, long id) {
                gyro.selectSource(types[position]);
            }
            public void onNothingSelected(AdapterView<?> parent) {}
        });
        root.addView(sources);
        aimButton = button("Enable aim", () -> { userPaused = aiming; setAim(!aiming); });
        root.addView(aimButton, new LinearLayout.LayoutParams(-1, dp(88)));
        row(root, hold("Left click", 1), hold("Right click", 2));
        row(root, button("Scroll up", () -> mouse.scroll(1)), button("Scroll down", () -> mouse.scroll(-1)));
        root.addView(button("Recenter", () -> { gyro.enable(aiming); }));

        root.addView(label("Sensitivity", 16));
        SeekBar speed = new SeekBar(activity);
        speed.setMax(2800);
        speed.setProgress((int)sensitivity - 200);
        slider(root, speed, n -> { sensitivity = n + 200; configure(); });
        root.addView(label("Steady-hand dead zone", 16));
        SeekBar threshold = new SeekBar(activity);
        threshold.setMax(60);
        threshold.setProgress((int)(deadZone * 1000));
        slider(root, threshold, n -> { deadZone = n / 1000.0; configure(); });

        Switch direction = new Switch(activity);
        direction.setText("Aim with top edge (point phone like a remote)");
        direction.setChecked(top);
        direction.setOnCheckedChangeListener((b, value) -> { top = value; configure(); });
        root.addView(direction);
        Switch x = new Switch(activity);
        x.setText("Invert horizontal");
        x.setChecked(invertX);
        x.setOnCheckedChangeListener((b, value) -> { invertX = value; configure(); });
        root.addView(x);
        Switch y = new Switch(activity);
        y.setText("Invert vertical");
        y.setChecked(invertY);
        y.setOnCheckedChangeListener((b, value) -> { invertY = value; configure(); });
        root.addView(y);

        root.addView(label("Bluetooth report rate", 16));
        Spinner rates = new Spinner(activity);
        int[] values = {60, 90, 120, 140, 160, 180, 200, 220, 240};
        String[] names = new String[values.length];
        int selected = 2;
        for (int i = 0; i < values.length; i++) {
            names[i] = values[i] + " Hz";
            if (values[i] == settings.getInt("rate", 120)) selected = i;
        }
        ArrayAdapter<String> items = new ArrayAdapter<>(activity, android.R.layout.simple_spinner_dropdown_item, names);
        rates.setAdapter(items);
        rates.setSelection(selected);
        rates.setOnItemSelectedListener(new AdapterView.OnItemSelectedListener() {
            public void onItemSelected(AdapterView<?> p, android.view.View v, int i, long id) {
                mouse.setReportRate(values[i]);
                settings.edit().putInt("rate", values[i]).apply();
            }
            public void onNothingSelected(AdapterView<?> p) {}
        });
        root.addView(rates);
        root.addView(label("Point the top edge at your screen with the phone held flat. Aim starts automatically when connected. Pause to reposition. If pairing fails, forget the phone on both devices and pair again.", 13));
        activity.setContentView(scroll);
    }


    private interface Changed {
        void value(int n);
    }


    private void slider(LinearLayout root, SeekBar bar, Changed action) {
        bar.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            public void onProgressChanged(SeekBar b, int n, boolean user) { if (user) action.value(n); }
            public void onStartTrackingTouch(SeekBar b) {}
            public void onStopTrackingTouch(SeekBar b) {}
        });
        root.addView(bar);
    }


    private Button hold(String title, int mask) {
        Button b = button(title, () -> {});
        b.setOnTouchListener((v, event) -> {
            switch (event.getActionMasked()) {
                case MotionEvent.ACTION_DOWN:
                    v.getParent().requestDisallowInterceptTouchEvent(true);
                    mouse.setButton(mask, true);
                    v.setPressed(true);
                    return true;
                case MotionEvent.ACTION_UP:
                case MotionEvent.ACTION_CANCEL:
                    mouse.setButton(mask, false);
                    v.setPressed(false);
                    if (event.getActionMasked() == MotionEvent.ACTION_UP) v.performClick();
                    return true;
                default: return true;
            }
        });
        return b;
    }


    private void configure() {
        gyro.configure(sensitivity, deadZone, top, invertX, invertY);
        settings.edit().putInt("sensitivity", (int)sensitivity).putInt("dead_zone_v2", (int)Math.round(deadZone * 1000))
                .putBoolean("top_v2", top).putBoolean("invert_x", invertX).putBoolean("invert_y", invertY).apply();
    }


    private void setAim(boolean active) {
        aiming = active && mouse.connected();
        gyro.enable(aiming);
        aimButton.setText(aiming ? "Pause aim" : "Enable aim");
        aimStatus.setText(aiming ? "Aim active" : "Aim paused");
    }


    public void resumeSensors() {
        gyro.start();
        setAim(mouse.connected() && !userPaused);
        aimButton.setEnabled(mouse.connected());
    }


    public void pauseAim() {
        userPaused = true;
        setAim(false);
        mouse.release();
    }


    public void close() {
        pauseAim();
        gyro.stop();
    }


    public void suspendSensors() {
        setAim(false);
        mouse.release();
        gyro.stop();
    }


    public void showStatus(String message) {
        status.setText(message);
        boolean connected = mouse.connected();
        if (!connected) {
            setAim(false);
            userPaused = false;
            mouse.release();
        } else if (!previouslyConnected) {
            userPaused = false;
            setAim(true);
        }
        previouslyConnected = connected;
        discover.setEnabled(mouse.ready() && !mouse.connected());
        paired.setEnabled(mouse.ready() && !mouse.connected());
        disconnect.setEnabled(mouse.connected());
        aimButton.setEnabled(mouse.connected());
    }
}
