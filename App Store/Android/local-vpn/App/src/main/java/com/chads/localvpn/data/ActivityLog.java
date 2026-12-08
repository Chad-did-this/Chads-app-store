package com.chads.localvpn.data;

import java.util.ArrayDeque;
import java.util.concurrent.atomic.AtomicLong;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;

public final class ActivityLog {
    public static volatile String status = "Stopped";
    public static final AtomicLong allowed = new AtomicLong(), blocked = new AtomicLong(), errors = new AtomicLong(), dropped = new AtomicLong();
    public static volatile long sentBytes, receivedBytes;
    private static final ArrayDeque<String> rows = new ArrayDeque<>();
    public static synchronized void add(String type, String detail) {
        if (rows.size() >= 500) rows.removeLast();
        rows.addFirst(new SimpleDateFormat("hh:mm:ss a", Locale.US).format(new Date()) + "  " + type + "  " + detail);
    }
    public static synchronized String snapshot() { return String.join("\n", rows); }
    public static synchronized void clear() { rows.clear(); allowed.set(0); blocked.set(0); errors.set(0); dropped.set(0); }
}
