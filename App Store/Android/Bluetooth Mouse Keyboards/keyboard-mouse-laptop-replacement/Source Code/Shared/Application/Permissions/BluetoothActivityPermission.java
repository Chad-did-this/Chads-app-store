package com.chad.laptopreplacement.screen;

import android.Manifest;
import android.app.Activity;
import android.content.pm.PackageManager;
import android.os.Build;

final class BluetoothActivityPermission {
    static boolean permission(Activity activity) {
        return Build.VERSION.SDK_INT < 31 ||
            (activity.checkSelfPermission(Manifest.permission.BLUETOOTH_CONNECT)==PackageManager.PERMISSION_GRANTED &&
             activity.checkSelfPermission(Manifest.permission.BLUETOOTH_ADVERTISE)==PackageManager.PERMISSION_GRANTED);
    }
}
