package com.chads.localvpn.ui;

import android.app.Activity;
import android.content.Intent;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.widget.*;
import com.chads.localvpn.core.control.VpnController;
import com.chads.localvpn.data.SavedVpnSettings;
import com.chads.localvpn.home.HomePage;
import com.chads.localvpn.shared.pages.FeaturePage;

public final class MainActivity extends Activity {
    private SavedVpnSettings settings;
    private VpnController controller;
    private FeaturePage current;
    private final Handler timer = new Handler(Looper.getMainLooper());
    private final Runnable refresh = new Runnable() {
        @Override
        public void run() {
            if (current != null) current.refresh();
            timer.postDelayed(this, 1000);
        }
    };

    @Override
    public void onCreate(Bundle state) {
        super.onCreate(state);
        settings = new SavedVpnSettings(this);
        controller = new VpnController(this, settings);
        home();
    }

    public SavedVpnSettings settings() {

        return settings;
    }
    public VpnController controller() {

        return controller;
    }

    public void home() { open(new HomePage(this)); }

    public void open(FeaturePage page) {
        current = page;
        ScrollView scroll = new ScrollView(this);
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setPadding(24, 28, 24, 28);
        scroll.addView(root);
        setContentView(scroll);

        if (!(page instanceof HomePage)) {
            Button back = new Button(this);
            back.setText("Back to Home");
            back.setOnClickListener(view -> home());
            root.addView(back);
        }

        page.attach(root);
        page.refresh();
    }

    @Override
    public void onBackPressed() {
        if (current instanceof HomePage) super.onBackPressed();
        else home();
    }

    @Override
    protected void onActivityResult(int request, int result, Intent data) {
        super.onActivityResult(request, result, data);
        controller.permissionResult(request, result);
    }

    @Override
    protected void onResume() {
        super.onResume();
        timer.removeCallbacks(refresh);
        timer.post(refresh);
    }

    @Override
    protected void onPause() {
        timer.removeCallbacks(refresh);
        super.onPause();
    }
}
