package com.chads.localvpn.features.activitylog;

import android.content.Intent;
import android.widget.TextView;
import com.chads.localvpn.data.VpnActivityLog;
import com.chads.localvpn.shared.pages.FeaturePage;
import com.chads.localvpn.ui.MainActivity;

public final class ActivityLogPage extends FeaturePage {

    private static final long NO_DISPLAYED_LOG_REVISION = -1;

    private TextView activityLogText;
    private long displayedLogRevision = NO_DISPLAYED_LOG_REVISION;

    public ActivityLogPage(MainActivity hostActivity) {

        super(hostActivity);
    }

    @Override
    public String getPageTitle() {

        return "Activity Log";
    }

    @Override
    protected void buildPageContent() {

        addTextLabel("Latest 500 events; RAM only. Logs may reveal browsing destinations. Share only when intended.", BODY_TEXT_SIZE_SP);

        addActionButton("Share activity log (details hidden)", this::shareActivityLog);

        addActionButton("Share with destination details", () -> shareActivityLogText(VpnActivityLog.getActivityLogText()));

        addActionButton("Clear activity", this::clearAndRefreshActivityLog);

        activityLogText = addTextLabel("", LOG_ENTRY_TEXT_SIZE_SP);

        activityLogText.setTextIsSelectable(true);
    }

    private void shareActivityLog() {

        shareActivityLogText(VpnActivityLog.getShareableActivityLogText());
    }

    private void shareActivityLogText(String logText) {

        Intent shareActivityLogIntent = new Intent(Intent.ACTION_SEND)
            .setType("text/plain")
            .putExtra(Intent.EXTRA_TEXT, logText);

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
