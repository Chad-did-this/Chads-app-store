package com.chads.localvpn.data;

import java.util.ArrayDeque;
import java.time.OffsetDateTime;
import java.time.format.DateTimeFormatter;
import com.chads.localvpn.vpn.lifecycle.VpnSessionCancellationToken;

public final class VpnActivityLog {
    private static final int MAX_LOG_ROWS = 500;
    private static final ArrayDeque<String> rows = new ArrayDeque<>();
    private static long revision;
    private static long evicted;

    public static void add(VpnSessionCancellationToken token, String type, String detail) {
        add(type, "session=" + token.id + " " + detail);
    }

    public static synchronized void add(String type, String detail) {
        if (rows.size() >= MAX_LOG_ROWS) {
            rows.removeLast();
            evicted++;
        }

        rows.addFirst(OffsetDateTime.now().format(DateTimeFormatter.ISO_OFFSET_DATE_TIME) + " " + type + " " + detail);
        revision++;
    }
    public static synchronized String snapshot() {
        return "Evicted events: " + evicted + "\n" + String.join("\n", rows);
    }

    public static synchronized long revision() {
        return revision;
    }

    public static synchronized void clear() {
        rows.clear();
        evicted = 0;
        revision++;
    }
}
