package com.chads.localvpn.features.activitylog;

import android.content.Intent;
import android.widget.TextView;
import com.chads.localvpn.data.VpnActivityLog;
import com.chads.localvpn.shared.pages.FeaturePage;
import com.chads.localvpn.ui.MainActivity;

public final class ActivityLogPage extends FeaturePage {

    private TextView activityLogText;
    private long displayedLogRevision = -1;

    public ActivityLogPage(MainActivity hostActivity) {

        super(hostActivity);
    }

    @Override
    public String getPageTitle() {

        return "Activity Log";
    }

    @Override
    protected void buildPageContent() {

        addTextLabel("Latest 500 events; RAM only. Logs may reveal browsing destinations. Share only when intended.", 16);

        addActionButton("Share activity log", this::shareActivityLog);

        addActionButton("Clear activity", this::clearAndRefreshActivityLog);

        activityLogText = addTextLabel("", 13);

        activityLogText.setTextIsSelectable(true);
    }

    private void shareActivityLog() {

        Intent shareActivityLogIntent = new Intent(Intent.ACTION_SEND)
            .setType("text/plain")
            .putExtra(Intent.EXTRA_TEXT, VpnActivityLog.getActivityLogText());

        hostActivity.startActivity(Intent.createChooser(shareActivityLogIntent, "Export activity"));
    }

    private void clearAndRefreshActivityLog() {

        VpnActivityLog.clearActivityLog();

        refreshDisplayedPageData();
    }

    @Override
    public void refreshDisplayedPageData() {

        long currentLogRevision = VpnActivityLog.getActivityLogRevision();

        if (currentLogRevision != displayedLogRevision) {

            activityLogText.setText(VpnActivityLog.getActivityLogText());

            displayedLogRevision = currentLogRevision;
        }
    }
}
