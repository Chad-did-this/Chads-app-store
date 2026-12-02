package com.chad.rammanager.apps;

import android.content.Context;
import android.content.Intent;
import android.content.pm.ResolveInfo;
import android.net.Uri;
import android.provider.Settings;
import java.util.List;
import java.util.TreeMap;

public final class AppSettings {
    private final Context context;

    public AppSettings(Context context) {
        this.context = context;
    }


    public TreeMap<String,String> launchable() {
        List<ResolveInfo> apps = context.getPackageManager().queryIntentActivities(
                new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER), 0);
        TreeMap<String,String> labels = new TreeMap<>(String.CASE_INSENSITIVE_ORDER);
        for (ResolveInfo app : apps) {
            String packageName = app.activityInfo.packageName;
            labels.put(app.loadLabel(context.getPackageManager()) + " — " + packageName, packageName);
        }
        return labels;
    }


    public Intent details(String packageName) {
        return new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:" + packageName));
    }
}
