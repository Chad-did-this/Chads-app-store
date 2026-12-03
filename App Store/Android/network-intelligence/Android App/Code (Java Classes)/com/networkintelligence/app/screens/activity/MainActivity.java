package com.networkintelligence.app.screens.activity;

import android.Manifest;
import android.app.Activity;
import android.app.AlertDialog;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.pm.PackageManager;
import android.graphics.Typeface;
import android.net.Uri;
import android.net.wifi.WifiManager;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.provider.Settings;
import android.widget.HorizontalScrollView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import com.networkintelligence.app.R;
import com.networkintelligence.app.networkconnection.WifiConnectionSnapshot;
import com.networkintelligence.app.devicediscovery.DeviceScanner;
import com.networkintelligence.app.devicediscovery.DiscoveredDevice;
import com.networkintelligence.app.devicediscovery.Ipv4ScanScope;
import com.networkintelligence.app.internetdiagnostics.InternetDiagnostics;
import com.networkintelligence.app.backgroundtasks.CancellationToken;
import com.networkintelligence.app.screens.components.AppViews;
import com.networkintelligence.app.screens.navigation.AppPage;
import com.networkintelligence.app.screens.navigation.PageActions;
import com.networkintelligence.app.screens.pages.devices.DevicesPage;
import com.networkintelligence.app.screens.pages.internet.InternetPage;
import com.networkintelligence.app.screens.pages.map.MapPage;
import com.networkintelligence.app.screens.pages.nearbywifi.NearbyWifiPage;
import com.networkintelligence.app.screens.pages.overview.OverviewPage;
import com.networkintelligence.app.screens.pages.security.SecurityPage;
import com.networkintelligence.app.screens.state.DiagnosticsState;

import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;

public final class MainActivity extends Activity implements PageActions {
    private static final int LOCATION_PERMISSION_REQUEST = 1;
    private static final int NETWORK_CHECK_INTERVAL_MS = 1500;

    private final ExecutorService diagnosticWorker = Executors.newSingleThreadExecutor();
    private final Handler mainHandler = new Handler(Looper.getMainLooper());
    private final DiagnosticsState state = new DiagnosticsState();

    private LinearLayout pageBody;
    private TextView statusLabel;
    private AppViews views;
    private AppPage currentPage = AppPage.OVERVIEW;
    private CancellationToken activeCancellation;
    private Future<?> activeTask;
    private boolean receiverRegistered;
    private boolean locationRequested;
    private boolean refreshAfterSettings;

    private final Runnable networkWatch = new Runnable() {
        @Override
        public void run() {
            if (state.connection != null && !state.connection.isCurrent()) {
                invalidateConnection();
            }

            mainHandler.postDelayed(this, NETWORK_CHECK_INTERVAL_MS);
        }
    };

    private final BroadcastReceiver wifiScanReceiver = new BroadcastReceiver() {
        @Override
        public void onReceive(Context context, Intent intent) {
            if (WifiManager.SCAN_RESULTS_AVAILABLE_ACTION.equals(intent.getAction())
                && currentPage == AppPage.NEARBY_WIFI) {
                boolean updated = intent.getBooleanExtra(WifiManager.EXTRA_RESULTS_UPDATED, false);
                statusLabel.setText(updated ? R.string.status_nearby_updated : R.string.status_nearby_cached);
                renderPage();
            }
        }
    };


    @Override
    public void onCreate(Bundle savedState) {
        super.onCreate(savedState);

        if (savedState != null) {
            locationRequested = savedState.getBoolean("locationRequested", false);

            try {
                currentPage = AppPage.valueOf(savedState.getString("page", AppPage.OVERVIEW.name()));
            } catch (IllegalArgumentException ignored) {
                currentPage = AppPage.OVERVIEW;
            }
        }

        buildInterface();
        refreshConnection();
    }


    @Override
    protected void onStart() {
        super.onStart();
        IntentFilter filter = new IntentFilter(WifiManager.SCAN_RESULTS_AVAILABLE_ACTION);

        if (Build.VERSION.SDK_INT >= 33) {
            registerReceiver(wifiScanReceiver, filter, Context.RECEIVER_NOT_EXPORTED);
        } else {
            registerReceiver(wifiScanReceiver, filter);
        }

        receiverRegistered = true;
        mainHandler.post(networkWatch);
    }


    @Override
    protected void onResume() {
        super.onResume();

        if (refreshAfterSettings) {
            refreshAfterSettings = false;
            refreshConnection();
        } else if (state.connection != null && !state.connection.isCurrent()) {
            invalidateConnection();
        } else {
            renderPage();
        }
    }


    @Override
    protected void onStop() {
        mainHandler.removeCallbacks(networkWatch);

        if (receiverRegistered) {
            unregisterReceiver(wifiScanReceiver);
            receiverRegistered = false;
        }

        if (state.isBusy()) {
            stopActiveWork();
            statusLabel.setText(R.string.status_stopped_background);
        }

        super.onStop();
    }


    @Override
    protected void onDestroy() {
        stopActiveWork();
        mainHandler.removeCallbacksAndMessages(null);
        diagnosticWorker.shutdownNow();
        super.onDestroy();
    }


    @Override
    protected void onSaveInstanceState(Bundle savedState) {
        savedState.putString("page", currentPage.name());
        savedState.putBoolean("locationRequested", locationRequested);
        super.onSaveInstanceState(savedState);
    }


    @Override
    public void onRequestPermissionsResult(int requestCode, String[] permissions, int[] results) {
        super.onRequestPermissionsResult(requestCode, permissions, results);

        if (requestCode == LOCATION_PERMISSION_REQUEST) {
            refreshConnection();

            if (checkSelfPermission(Manifest.permission.ACCESS_FINE_LOCATION) != PackageManager.PERMISSION_GRANTED) {
                statusLabel.setText(R.string.status_location_denied);
            }
        }
    }


    private void buildInterface() {
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackgroundColor(AppViews.BACKGROUND);
        root.setOnApplyWindowInsetsListener((view, insets) -> {
            view.setPadding(
                insets.getSystemWindowInsetLeft(), insets.getSystemWindowInsetTop(),
                insets.getSystemWindowInsetRight(), insets.getSystemWindowInsetBottom()
            );
            return insets;
        });

        pageBody = new LinearLayout(this);
        pageBody.setOrientation(LinearLayout.VERTICAL);
        views = new AppViews(this, pageBody);
        pageBody.setPadding(views.dp(14), views.dp(10), views.dp(14), views.dp(20));

        TextView brand = views.label("NETWORK INTELLIGENCE", 23, AppViews.TEXT);
        brand.setTypeface(null, Typeface.BOLD);
        brand.setPadding(views.dp(18), views.dp(16), views.dp(18), views.dp(4));
        root.addView(brand);

        statusLabel = views.label(getString(R.string.status_local_diagnostics), 13, AppViews.ACCENT);
        statusLabel.setPadding(views.dp(18), 0, views.dp(18), views.dp(12));
        root.addView(statusLabel);

        HorizontalScrollView navigationScroll = new HorizontalScrollView(this);
        navigationScroll.setHorizontalScrollBarEnabled(false);
        LinearLayout navigation = new LinearLayout(this);
        navigation.setPadding(views.dp(12), 0, views.dp(12), views.dp(5));

        for (AppPage page : AppPage.values()) {
            navigation.addView(views.button(page.title, true, () -> {
                currentPage = page;
                renderPage();
            }));
        }

        navigationScroll.addView(navigation);
        root.addView(navigationScroll);

        ScrollView pageScroll = new ScrollView(this);
        pageScroll.addView(pageBody);
        root.addView(pageScroll, new LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT, 0, 1
        ));
        setContentView(root);
    }


    private void renderPage() {
        pageBody.removeAllViews();

        if (currentPage == AppPage.NEARBY_WIFI) {
            NearbyWifiPage.render(views, this, this);
            return;
        }

        if (state.connection == null) {
            views.addSection("Wi-Fi unavailable", "Connect directly to Wi-Fi, then refresh the connection.");
            views.addButton("Refresh connection", true, this::refreshConnection);
            return;
        }

        switch (currentPage) {
            case DEVICES:
                DevicesPage.render(views, state, this);
                break;
            case MAP:
                MapPage.render(views, this, state, this);
                break;
            case SECURITY:
                SecurityPage.render(views, state, this);
                break;
            case INTERNET:
                InternetPage.render(views, state, this);
                break;
            default:
                OverviewPage.render(views, state, this);
        }
    }


    @Override
    public void refreshConnection() {
        stopActiveWork();
        state.resetResults();

        try {
            state.connection = new WifiConnectionSnapshot(this);
            statusLabel.setText(R.string.status_wifi_ready);
        } catch (IllegalStateException | SecurityException unavailable) {
            state.connection = null;
            statusLabel.setText(unavailable.getMessage());
        }

        renderPage();
    }


    private void invalidateConnection() {
        stopActiveWork();
        state.resetResults();
        state.connection = null;
        statusLabel.setText(R.string.status_wifi_changed);
        renderPage();
    }


    @Override
    public void requestDeviceScan() {
        if (!canStartDiagnostic()) {
            return;
        }

        WifiConnectionSnapshot connection = state.connection;

        if (Ipv4ScanScope.targets(connection.ipv4Address(), connection.prefixLength()).isEmpty()) {
            statusLabel.setText(R.string.status_no_scan_range);
            return;
        }

        new AlertDialog.Builder(this)
            .setTitle("Scan this private network?")
            .setMessage("Use on a network you own or have permission to inspect. Checks up to 255 local IPv4 "
                + "addresses and seven common TCP services without sending application commands.")
            .setNegativeButton("Cancel", null)
            .setPositiveButton("Scan", (dialog, selection) -> startDeviceScan(connection))
            .show();
    }


    private void startDeviceScan(WifiConnectionSnapshot connection) {
        if (!canStartDiagnostic() || connection != state.connection) {
            return;
        }

        CancellationToken cancellation = new CancellationToken();
        activeCancellation = cancellation;
        state.scanning = true;
        state.scanCompleted = false;
        state.devices.clear();
        statusLabel.setText(R.string.status_scanning);
        renderPage();

        activeTask = diagnosticWorker.submit(() -> {
            try {
                List<DiscoveredDevice> devices = DeviceScanner.scan(connection, cancellation, progress -> {
                    if (progress % 5 == 0 || progress == 100) {
                        mainHandler.post(() -> {
                            if (acceptResult(cancellation, connection)) {
                                statusLabel.setText(getString(R.string.status_scan_progress, progress));
                            }
                        });
                    }
                });

                mainHandler.post(() -> {
                    if (acceptResult(cancellation, connection)) {
                        state.devices = devices;
                        state.scanCompleted = true;
                        finishActiveWork();
                        statusLabel.setText(getResources().getQuantityString(
                            R.plurals.status_scan_complete, devices.size(), devices.size()
                        ));
                        renderPage();
                    }
                });
            } catch (Exception failure) {
                reportFailure(cancellation, connection, "Device scan stopped or unavailable.");
            }
        });
    }


    @Override
    public void requestInternetTest() {
        if (!canStartDiagnostic()) {
            return;
        }

        WifiConnectionSnapshot connection = state.connection;
        new AlertDialog.Builder(this)
            .setTitle("External diagnostics")
            .setMessage("Contacts ipinfo.io and speed.cloudflare.com via HTTPS. These providers see your public IP. "
                + "Downloads up to 1 MB for a short speed estimate. No device list is sent.")
            .setNegativeButton("Cancel", null)
            .setPositiveButton("Test", (dialog, selection) -> startInternetTest(connection))
            .show();
    }


    private void startInternetTest(WifiConnectionSnapshot connection) {
        if (!canStartDiagnostic() || connection != state.connection) {
            return;
        }

        CancellationToken cancellation = new CancellationToken();
        activeCancellation = cancellation;
        state.testingInternet = true;
        state.internetResult = "Testing…";
        statusLabel.setText(R.string.status_testing_internet);
        renderPage();

        activeTask = diagnosticWorker.submit(() -> {
            try {
                String result = InternetDiagnostics.inspect(connection, cancellation);

                mainHandler.post(() -> {
                    if (acceptResult(cancellation, connection)) {
                        state.internetResult = result;
                        finishActiveWork();
                        statusLabel.setText(R.string.status_test_complete);
                        renderPage();
                    }
                });
            } catch (Exception failure) {
                reportFailure(cancellation, connection, "Internet diagnostics unavailable.");
            }
        });
    }


    private boolean canStartDiagnostic() {
        if (state.isBusy() || isFinishing() || isDestroyed()) {
            return false;
        }

        if (state.connection == null || !state.connection.isCurrent()) {
            invalidateConnection();
            return false;
        }

        return true;
    }


    private boolean acceptResult(CancellationToken cancellation, WifiConnectionSnapshot connection) {
        if (activeCancellation != cancellation || cancellation.isCancelled() || isFinishing() || isDestroyed()) {
            return false;
        }

        if (connection != state.connection || !connection.isCurrent()) {
            invalidateConnection();
            return false;
        }

        return true;
    }


    private void reportFailure(
        CancellationToken cancellation,
        WifiConnectionSnapshot connection,
        String message
    ) {
        mainHandler.post(() -> {
            if (acceptResult(cancellation, connection)) {
                if (state.testingInternet) {
                    state.internetResult = message;
                }

                finishActiveWork();
                statusLabel.setText(message);
                renderPage();
            }
        });
    }


    private void finishActiveWork() {
        activeCancellation = null;
        activeTask = null;
        state.scanning = false;
        state.testingInternet = false;
    }


    private void stopActiveWork() {
        CancellationToken cancellation = activeCancellation;
        Future<?> task = activeTask;

        if (state.testingInternet) {
            state.internetResult = "Test cancelled.";
        }

        finishActiveWork();

        if (task != null) {
            task.cancel(true);
        }

        if (cancellation != null) {
            cancellation.cancel();
        }
    }


    @Override
    public void cancelDiagnostics() {
        stopActiveWork();
        statusLabel.setText(R.string.status_cancelled);
        renderPage();
    }


    @Override
    @SuppressWarnings("deprecation")
    public void requestNearbyScan() {
        if (checkSelfPermission(Manifest.permission.ACCESS_FINE_LOCATION) != PackageManager.PERMISSION_GRANTED) {
            requestLocationPermission();
            return;
        }

        WifiManager wifiManager = getApplicationContext().getSystemService(WifiManager.class);

        try {
            boolean accepted = wifiManager != null && wifiManager.startScan();
            statusLabel.setText(accepted
                ? R.string.status_nearby_requested
                : R.string.status_nearby_unavailable);
        } catch (SecurityException unavailable) {
            statusLabel.setText(R.string.status_wifi_scan_permission);
        }
    }


    @Override
    public void requestLocationPermission() {
        if (checkSelfPermission(Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED) {
            refreshConnection();
            return;
        }

        if (locationRequested && !shouldShowRequestPermissionRationale(Manifest.permission.ACCESS_FINE_LOCATION)) {
            Intent settings = new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS);
            settings.setData(Uri.fromParts("package", getPackageName(), null));
            refreshAfterSettings = true;
            startActivity(settings);
            return;
        }

        locationRequested = true;
        requestPermissions(new String[] {
            Manifest.permission.ACCESS_FINE_LOCATION,
            Manifest.permission.ACCESS_COARSE_LOCATION
        }, LOCATION_PERMISSION_REQUEST);
    }
}
