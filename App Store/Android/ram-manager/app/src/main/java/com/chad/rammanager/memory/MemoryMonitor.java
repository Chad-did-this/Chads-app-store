package com.chad.rammanager.memory;

import android.app.ActivityManager;
import android.content.Context;
import java.util.Locale;

public final class MemoryMonitor {
    private final ActivityManager manager;

    public MemoryMonitor(Context context) {
        manager = context.getSystemService(ActivityManager.class);
    }

    public ActivityManager.MemoryInfo read() {
        ActivityManager.MemoryInfo info = new ActivityManager.MemoryInfo();
        manager.getMemoryInfo(info);
        return info;
    }

    public static String gib(long bytes) {
        return String.format(Locale.US, "%.2f GiB", bytes / 1073741824.0);
    }
}