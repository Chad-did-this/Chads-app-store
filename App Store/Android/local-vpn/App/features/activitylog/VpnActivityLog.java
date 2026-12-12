package com.chads.localvpn.data;

import java.util.ArrayDeque;
import com.chads.localvpn.vpn.lifecycle.VpnSessionCancellationToken;

public final class VpnActivityLog {

    private static final int MAX_LOG_ROWS = 500;
    private static final ArrayDeque<ActivityLogEntry> activityLogRows = new ArrayDeque<>();
    private static long activityLogRevision;
    private static long discardedLogEventCount;

    private VpnActivityLog() {}

    public static void recordActivityLogEvent(VpnSessionCancellationToken token, String eventType, String eventDetails) {

        token.runIfActive(() -> recordEntry(new ActivityLogEntry(eventType, eventDetails, token.sessionGenerationId)));
    }

    public static void recordActivityLogEvent(String eventType, String eventDetails) {

        recordEntry(new ActivityLogEntry(eventType, eventDetails, null));
    }

    private static synchronized void recordEntry(ActivityLogEntry entry) {

        if (activityLogRows.size() >= MAX_LOG_ROWS) {
            activityLogRows.removeLast();
            discardedLogEventCount++;
        }

        activityLogRows.addFirst(entry);
        activityLogRevision++;
    }

    public static synchronized String getActivityLogText() {

        return formatActivityLogEntries(true);
    }

    public static synchronized String getShareableActivityLogText() {

        return formatActivityLogEntries(false);
    }

    private static String formatActivityLogEntries(boolean includeDestinationDetails) {

        StringBuilder logText = new StringBuilder("Evicted events: " + discardedLogEventCount);

        for (ActivityLogEntry entry : activityLogRows) {
            logText.append('\n').append(entry.formatActivityLogEntry(includeDestinationDetails));
        }

        return logText.toString();
    }

    public static synchronized long getActivityLogRevision() {

        return activityLogRevision;
    }

    public static synchronized void clearActivityLog() {

        activityLogRows.clear();
        discardedLogEventCount = 0;
        activityLogRevision++;
    }
}
