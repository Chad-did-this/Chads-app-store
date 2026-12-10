package com.chads.localvpn.features.appfirewall;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.Intent;
import android.content.pm.ResolveInfo;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.function.Consumer;

public final class InstalledAppPicker {

    private InstalledAppPicker() {}

    public static void showInstalledApplicationPicker(Activity activity, Set<String> selectedApplicationPackages,
            Consumer<Set<String>> onApplySelection) {

        Map<String, String> applicationLabelsByPackage = findSelectableInstalledApplications(activity);

        List<String> sortedApplicationPackages = sortPackagesByDisplayName(applicationLabelsByPackage);

        String[] applicationDisplayLabels = new String[sortedApplicationPackages.size()];
        boolean[] applicationSelectionStates = new boolean[sortedApplicationPackages.size()];

        Set<String> draftApplicationSelection = new HashSet<>(selectedApplicationPackages);

        for (int applicationIndex = 0; applicationIndex < sortedApplicationPackages.size();
                applicationIndex++) {

            String applicationPackage = sortedApplicationPackages.get(applicationIndex);

            applicationDisplayLabels[applicationIndex] = applicationLabelsByPackage.get(applicationPackage);
            applicationSelectionStates[applicationIndex] = draftApplicationSelection.contains(applicationPackage);
        }

        showApplicationSelectionDialog(activity, sortedApplicationPackages, applicationDisplayLabels,
            applicationSelectionStates, draftApplicationSelection, onApplySelection);
    }

    private static Map<String, String> findSelectableInstalledApplications(Activity activity) {

        Intent launcherApplicationQuery = new Intent(Intent.ACTION_MAIN)
            .addCategory(Intent.CATEGORY_LAUNCHER);

        List<ResolveInfo> matchingApplications = activity.getPackageManager()
            .queryIntentActivities(launcherApplicationQuery, 0);

        Map<String, String> applicationLabelsByPackage = new TreeMap<>();

        for (ResolveInfo installedApplication : matchingApplications) {

            String applicationPackage = installedApplication.activityInfo.packageName;

            if (!applicationPackage.equals(activity.getPackageName())) {

                String applicationDisplayName = installedApplication.loadLabel(activity.getPackageManager())
                    + " (" + applicationPackage + ")";

                applicationLabelsByPackage.put(applicationPackage, applicationDisplayName);
            }
        }

        return applicationLabelsByPackage;
    }

    private static List<String> sortPackagesByDisplayName(Map<String, String> applicationLabelsByPackage) {

        List<String> sortedApplicationPackages = new ArrayList<>(applicationLabelsByPackage.keySet());

        sortedApplicationPackages.sort(Comparator.comparing(
            applicationLabelsByPackage::get, String.CASE_INSENSITIVE_ORDER));

        return sortedApplicationPackages;
    }

    private static void showApplicationSelectionDialog(Activity activity,
            List<String> sortedApplicationPackages, String[] applicationDisplayLabels,
            boolean[] applicationSelectionStates, Set<String> draftApplicationSelection,
            Consumer<Set<String>> onApplySelection) {

        new AlertDialog.Builder(activity)
            .setTitle("Block network access")
            .setMultiChoiceItems(applicationDisplayLabels, applicationSelectionStates,
                (dialog, applicationIndex, isApplicationSelected) -> {

                    String applicationPackage = sortedApplicationPackages.get(applicationIndex);

                    if (isApplicationSelected) {

                        draftApplicationSelection.add(applicationPackage);

                    } else {

                        draftApplicationSelection.remove(applicationPackage);
                    }
                })
            .setPositiveButton("Apply", (dialog, buttonIndex) ->
                onApplySelection.accept(draftApplicationSelection))
            .setNegativeButton("Cancel", null)
            .showInstalledApplicationPicker();
    }
}
