package com.networkintelligence.app.internet.ui;

import android.app.AlertDialog;
import com.networkintelligence.app.shared.ui.PageView;

public final class InternetPage {
    public static void render(PageView view, String internet, boolean testing, boolean scanning, Runnable startInternet) {
        view.section("Internet diagnostics",internet);
        view.add(view.button(testing ? "Test running…" : "Run optional internet test", () -> {
            if (scanning || testing) return;
            new AlertDialog.Builder(view.context()).setTitle("External diagnostics").setMessage("Contacts ipinfo.io and speed.cloudflare.com via HTTPS. Those providers will see your public IP. Downloads up to 1 MB for a short speed estimate. No device list is sent.").setNegativeButton("Cancel",null).setPositiveButton("Test", (d,w) -> startInternet.run()).show();
        }));
        view.section("Measurement limits", "HTTPS latency includes connection setup. Short download estimate is not a full speed test. Upload speed and packet loss are not measured in this version.");
    }
}
