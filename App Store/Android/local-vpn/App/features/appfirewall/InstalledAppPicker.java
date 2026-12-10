package com.chads.localvpn.features.appfirewall;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.Intent;
import android.content.pm.ResolveInfo;
import java.util.*;
import java.util.function.Consumer;

public final class InstalledAppPicker {
    private InstalledAppPicker() {}

    public static void show(Activity activity, Set<String> selected, Consumer<Set<String>> onApply) {
        Intent launcher = new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER);
        List<ResolveInfo> matches = activity.getPackageManager().queryIntentActivities(launcher, 0);
        Map<String, String> names = new TreeMap<>();

        for (ResolveInfo item : matches) {
            String id = item.activityInfo.packageName;
            if (!id.equals(activity.getPackageName()))
                names.put(id, item.loadLabel(activity.getPackageManager()) + " (" + id + ")");
        }

        List<String> keys = new ArrayList<>(names.keySet());
        keys.sort(Comparator.comparing(names::get, String.CASE_INSENSITIVE_ORDER));
        String[] labels = new String[keys.size()];
        boolean[] checked = new boolean[keys.size()];
        Set<String> draft = new HashSet<>(selected);

        for (int i = 0; i < keys.size(); i++) {
            labels[i] = names.get(keys.get(i));
            checked[i] = draft.contains(keys.get(i));
        }

        new AlertDialog.Builder(activity).setTitle("Block network access")
            .setMultiChoiceItems(labels, checked, (dialog, index, on) -> {
                if (on) draft.add(keys.get(index));
                else draft.remove(keys.get(index));
            })
            .setPositiveButton("Apply", (dialog, index) -> onApply.accept(draft))
            .setNegativeButton("Cancel", null).show();
    }
}
