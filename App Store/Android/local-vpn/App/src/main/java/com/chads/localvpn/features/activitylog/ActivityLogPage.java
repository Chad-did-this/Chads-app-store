package com.chads.localvpn.features.activitylog;

import android.content.Intent;
import android.widget.TextView;
import com.chads.localvpn.data.ActivityLog;
import com.chads.localvpn.shared.pages.FeaturePage;
import com.chads.localvpn.ui.MainActivity;

public final class ActivityLogPage extends FeaturePage {
    private TextView log;
    private long renderedRevision = -1;
    public ActivityLogPage(MainActivity host) { super(host); }
    @Override public String title() { return "Activity Log"; }

    @Override protected void build() {
        label("Latest 500 events; RAM only. Logs may reveal browsing destinations. Share only when intended.", 16);
        button("Share activity log", () -> {
            Intent send = new Intent(Intent.ACTION_SEND).setType("text/plain")
                .putExtra(Intent.EXTRA_TEXT, ActivityLog.snapshot());
            host.startActivity(Intent.createChooser(send, "Export activity"));
        });
        button("Clear activity", () -> { ActivityLog.clear(); refresh(); });
        log = label("", 13);
        log.setTextIsSelectable(true);
    }

    @Override public void refresh() {
        long revision = ActivityLog.revision();
        if (revision != renderedRevision) {
            log.setText(ActivityLog.snapshot());
            renderedRevision = revision;
        }
    }
}
