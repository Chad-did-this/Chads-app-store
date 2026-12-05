package com.chad.laptopreplacement.screen;

import android.app.Activity;
import android.app.ActivityManager;
import android.content.Intent;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.os.Process;
import android.widget.LinearLayout;
import android.widget.TextView;
import java.util.List;

public final class AppProcessRestartActivity extends Activity {
    private static final String OLD_PROCESS_ID = "old_process_id";
    private static final int MAXIMUM_CHECKS = 30;

    private final Handler handler = new Handler(Looper.getMainLooper());
    private TextView status;
    private int oldPid;
    private int checks;
    private boolean started;





    static void request(Activity activity) {
        Intent restart = new Intent(activity,AppProcessRestartActivity.class);
        restart.putExtra(OLD_PROCESS_ID,Process.myPid());
        restart.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TASK);
        activity.startActivity(restart);
    }





    @Override protected void onCreate(Bundle state) {
        super.onCreate(state);

        ApplicationPageWidgets widgets = new ApplicationPageWidgets(this);
        LinearLayout page = widgets.page(true);
        status = widgets.label("Restarting app...",20);
        page.addView(status);
        oldPid = getIntent().getIntExtra(OLD_PROCESS_ID,-1);
    }





    @Override protected void onResume() {
        super.onResume();
        if (started) return;

        started = true;
        restartMainProcess();
    }





    private void restartMainProcess() {
        if (oldPid <= 0 || oldPid == Process.myPid()) {
            showFailure("Restart could not identify the previous app process.");
            return;
        }

        Boolean running = isMainProcessRunning();

        if (running == null) {
            showFailure("Restart could not verify the previous app process.");
            return;
        }

        if (running) Process.killProcess(oldPid);

        handler.postDelayed(this::waitForMainProcessExit,100);
    }





    private Boolean isMainProcessRunning() {
        ActivityManager manager = getSystemService(ActivityManager.class);
        if (manager == null) return null;

        List<ActivityManager.RunningAppProcessInfo> processes = manager.getRunningAppProcesses();
        if (processes == null) return null;

        for (ActivityManager.RunningAppProcessInfo process : processes) {
            if (process.pid == oldPid) {
                return process.uid == Process.myUid()
                        && getApplicationInfo().processName.equals(process.processName);
            }
        }

        return false;
    }





    private void waitForMainProcessExit() {
        Boolean running = isMainProcessRunning();

        if (Boolean.FALSE.equals(running)) {
            Intent launch = new Intent(this,MainActivity.class);
            launch.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TASK);
            startActivity(launch);
            finishAndRemoveTask();
            return;
        }

        if (++checks >= MAXIMUM_CHECKS) {
            showFailure("Restart could not confirm that the previous process stopped. Open the app again.");
            return;
        }

        handler.postDelayed(this::waitForMainProcessExit,100);
    }





    private void showFailure(String message) {
        status.setText(message);
        status.setOnClickListener(view -> finishAndRemoveTask());
    }





    @Override protected void onDestroy() {
        handler.removeCallbacksAndMessages(null);
        super.onDestroy();
    }
}
