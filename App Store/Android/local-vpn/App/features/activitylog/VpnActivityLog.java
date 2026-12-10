package com.chads.localvpn.data;

import java.util.ArrayDeque;
import java.time.OffsetDateTime;
import java.time.format.DateTimeFormatter;
import com.chads.localvpn.vpn.lifecycle.VpnSessionCancellationToken;

public final class VpnActivityLog {
    private static final int MAX_LOG_ROWS = 500;
    private static final ArrayDeque<String> activityLogRows = new ArrayDeque<>();
    private static long revision;
    private static long discardedLogEventCount;

    public static void recordActivityLogEvent(VpnSessionCancellationToken sessionCancellationToken, String eventType, String eventDetails) {
        recordActivityLogEvent(eventType, "session=" + sessionCancellationToken.id + " " + eventDetails);
    }

    public static synchronized void recordActivityLogEvent(String eventType, String eventDetails) {
        if (activityLogRows.size() >= MAX_LOG_ROWS) {
            activityLogRows.removeLast();
            discardedLogEventCount++;
        }

        activityLogRows.addFirst(OffsetDateTime.now().format(DateTimeFormatter.ISO_OFFSET_DATE_TIME) + " " + eventType + " " + eventDetails);
        revision++;
    }

    public static synchronized String getActivityLogText() {
        return "Evicted events: " + discardedLogEventCount + "\n" + String.join("\n", activityLogRows);
    }

    public static synchronized long getActivityLogRevision() {
        return revision;
    }

    public static synchronized void clearActivityLog() {
        activityLogRows.clear();
        discardedLogEventCount = 0;
        revision++;
    }
}
