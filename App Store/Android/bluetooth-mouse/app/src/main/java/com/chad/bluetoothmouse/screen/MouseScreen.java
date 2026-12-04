package com.chad.bluetoothmouse.screen;

import android.app.Activity;
import android.graphics.Color;
import android.os.Build;
import android.view.Gravity;
import android.view.MotionEvent;
import android.widget.*;
import com.chad.bluetoothmouse.connection.BluetoothMouse;
import com.chad.bluetoothmouse.touch.Trackpad;

public final class MouseScreen {
    private final Activity activity;
    private final BluetoothMouse mouse;
    private final Runnable onStart, onStop, onDiscover, onChooseDevice;
    private TextView status;
    private Button discover, paired, disconnect;
    private Trackpad pad;

    public MouseScreen(Activity activity, BluetoothMouse mouse, Runnable onStart,
                       Runnable onStop, Runnable onDiscover, Runnable onChooseDevice) {
        this.activity = activity;
        this.mouse = mouse;
        this.onStart = onStart;
        this.onStop = onStop;
        this.onDiscover = onDiscover;
        this.onChooseDevice = onChooseDevice;
        buildScreen();
    }


    private int dp(float value) { return Math.round(value*activity.getResources().getDisplayMetrics().density); }

    private TextView label(String text, int size) {
        TextView v=new TextView(activity);
        v.setText(text); v.setTextSize(size); v.setTextColor(Color.rgb(224,232,243));
        return v;
    }

    private Button button(String title, Runnable action) {
        Button b=new Button(activity);
        b.setText(title); b.setAllCaps(false);
        b.setOnClickListener(v -> action.run());
        return b;
    }

    private void buildScreen() {
        LinearLayout root=new LinearLayout(activity);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setPadding(dp(16),dp(12),dp(16),dp(12));
        root.setBackgroundColor(Color.rgb(16,20,27));
        if (Build.VERSION.SDK_INT >= 35) {
            root.setOnApplyWindowInsetsListener((v,insets) -> {
                android.graphics.Insets bars=insets.getInsets(android.view.WindowInsets.Type.systemBars());
                v.setPadding(dp(16)+bars.left,dp(12)+bars.top,dp(16)+bars.right,dp(12)+bars.bottom);
                return insets;
            });
        }
        root.addView(label("Chad's Bluetooth Mouse",24));
        status=label("",14);
        status.setPadding(0,dp(6),0,dp(5));
        root.addView(status);
        LinearLayout actions=new LinearLayout(activity);
        actions.addView(button("Start mouse",onStart),new LinearLayout.LayoutParams(0,-2,1));
        actions.addView(button("Stop",onStop),new LinearLayout.LayoutParams(0,-2,1));
        root.addView(actions);
        LinearLayout pairing=new LinearLayout(activity);
        discover=button("Make discoverable",onDiscover);
        paired=button("Paired devices",onChooseDevice);
        pairing.addView(discover,new LinearLayout.LayoutParams(0,-2,1));
        pairing.addView(paired,new LinearLayout.LayoutParams(0,-2,1));
        root.addView(pairing);
        disconnect=button("Disconnect",() -> mouse.disconnect());
        root.addView(disconnect);
        pad=new Trackpad(activity,mouse);
        root.addView(pad,new LinearLayout.LayoutParams(-1,0,1));
        LinearLayout clicks=new LinearLayout(activity);
        clicks.addView(clickButton("Left click",1),new LinearLayout.LayoutParams(0,-2,1));
        clicks.addView(clickButton("Right click",2),new LinearLayout.LayoutParams(0,-2,1));
        root.addView(clicks);
        TextView sensitivity=label("Sensitivity: 1.5×",13);
        root.addView(sensitivity);
        SeekBar speed=new SeekBar(activity);
        speed.setMax(35); speed.setProgress(10);
        speed.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            public void onProgressChanged(SeekBar bar,int value,boolean user) {
                float gain=0.5f+value/10f;
                pad.sensitivity(gain);
                sensitivity.setText(String.format(java.util.Locale.US,"Sensitivity: %.1f×",gain));
            }
            public void onStartTrackingTouch(SeekBar b) {}
            public void onStopTrackingTouch(SeekBar b) {}
        });
        root.addView(speed);

        LinearLayout reportRate = new LinearLayout(activity);
        reportRate.setGravity(Gravity.CENTER_VERTICAL);
        reportRate.addView(label("Bluetooth update rate", 13), new LinearLayout.LayoutParams(0, -2, 1));
        Spinner rates = new Spinner(activity);
        String[] choices = {"20 Hz", "30 Hz", "60 Hz", "90 Hz", "120 Hz", "140 Hz",
                "160 Hz", "180 Hz", "200 Hz", "220 Hz", "240 Hz"};
        int[] values = {20, 30, 60, 90, 120, 140, 160, 180, 200, 220, 240};
        ArrayAdapter<String> rateAdapter = new ArrayAdapter<>(activity,
                android.R.layout.simple_spinner_item, choices);
        rateAdapter.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item);
        rates.setAdapter(rateAdapter);
        rates.setSelection(4);
        rates.setOnItemSelectedListener(new AdapterView.OnItemSelectedListener() {
            public void onItemSelected(AdapterView<?> parent, android.view.View view, int position, long id) {
                mouse.setReportRate(values[position]);
            }

            public void onNothingSelected(AdapterView<?> parent) {}
        });
        reportRate.addView(rates);
        root.addView(reportRate);

        TextView help=label("Pair from the other device's Bluetooth settings. Keep this app open. No receiver app needed.",12);
        help.setGravity(Gravity.CENTER);
        root.addView(help);
        activity.setContentView(root);
    }

    private Button clickButton(String text,int mask) {
        Button b=new Button(activity);
        b.setText(text); b.setAllCaps(false);
        b.setOnTouchListener((v,e) -> {
            if(e.getActionMasked()==MotionEvent.ACTION_DOWN) { mouse.setButton(mask,true); v.setPressed(true); return true; }
            if(e.getActionMasked()==MotionEvent.ACTION_UP || e.getActionMasked()==MotionEvent.ACTION_CANCEL) {
                mouse.setButton(mask,false); v.setPressed(false);
                if(e.getActionMasked()==MotionEvent.ACTION_UP) v.performClick();
                return true;
            }
            return true;
        });
        b.setOnClickListener(v -> {});
        return b;
    }

    public void showStatus(String message) {
        status.setText(message);
        if (pad != null && !mouse.connected()) pad.cancelGesture();
        discover.setEnabled(mouse.ready()&&!mouse.connected());
        paired.setEnabled(mouse.ready()&&!mouse.connected());
        disconnect.setEnabled(mouse.connected());
    }

    public void cancelGesture() {
        if (pad != null) pad.cancelGesture();
    }
}
