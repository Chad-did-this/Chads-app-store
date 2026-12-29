package com.sett.fileslauncher;

import android.app.Activity;
import android.content.ActivityNotFoundException;
import android.content.ComponentName;
import android.content.Intent;
import android.os.Bundle;

public final class MainActivity extends Activity {
    @Override
    protected void onCreate(Bundle state) {
        super.onCreate(state);
        Intent files = new Intent(Intent.ACTION_MAIN)
            .setComponent(new ComponentName(
                "com.google.android.documentsui",
                "com.android.documentsui.files.FilesActivity"))
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        try {
            startActivity(files);
        } catch (ActivityNotFoundException | SecurityException unavailable) {
            // The system Files activity is not available to this app on this device.
        } finally {
            finish();
        }
    }
}
