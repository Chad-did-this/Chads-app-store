package com.chad.laptopreplacement.screen;

import android.app.Activity;
import android.Manifest;
import android.bluetooth.BluetoothAdapter;
import android.bluetooth.BluetoothDevice;
import android.bluetooth.BluetoothManager;
import android.content.Intent;
import android.os.Handler;
import com.chad.laptopreplacement.connection.BluetoothMouseAndKeyboardController;
import com.chad.laptopreplacement.connection.SavedPairedComputer;

final class BluetoothApplicationSessionController {
    final Activity activity;
    private BluetoothAdapter adapter;
    BluetoothMouseAndKeyboardController mouse;
    private ApplicationNavigationController screen;
    private boolean requestedStart;
    private boolean quickRequested;
    private boolean resumed;
    private boolean previouslyConnected;
    private int recoveryAttempts;
    private SavedPairedComputer lastComputer;
    final Handler handler = new Handler(android.os.Looper.getMainLooper());
    final Runnable pairingTimeout = () -> {
        mouse.allowPairing(false);
        if (!mouse.connected() && mouse.ready()) showStatus("Pairing window ended. Select a paired device or retry.");
    };
    private final Runnable reconnect = () -> {
        if (!resumed || !requestedStart || mouse.connected() || mouse.connecting() || quickRequested) return;
        if (recoveryAttempts >= 2) return;
        recoveryAttempts++;
        quickRequested = true;
        start();
    };
    private final Runnable quickTimeout = () -> {
        if (quickRequested && !mouse.connected()) {
            quickRequested = false;
            mouse.stop();
            if (previouslyConnected && recoveryAttempts < 2 && resumed) {
                showStatus("Connection timed out. Retrying the saved computer.");
            } else {
                requestedStart = false;
                showStatus("Quick Start timed out. Start Bluetooth and choose a device again.");
            }
        }
    };

    BluetoothApplicationSessionController(Activity activity) {
        this.activity=activity;
        BluetoothManager manager = activity.getSystemService(BluetoothManager.class);
        adapter = manager == null ? null : manager.getAdapter();
        lastComputer = new SavedPairedComputer(activity);
        mouse = new BluetoothMouseAndKeyboardController(activity, adapter, this::showStatus);
        screen = new ApplicationNavigationController(activity, mouse, this::start, this::stop,
                this::discover, () -> PairedDevicePicker.show(activity, mouse, this::showStatus), this::quickStart, lastComputer::hasSaved);
        showStatus(adapter == null ? "This device has no Bluetooth adapter." : "Press Start mouse mode, then pair with your computer.");
    }

    private void stop() {
        requestedStart = false;
        quickRequested = false;
        previouslyConnected = false;
        recoveryAttempts = 0;
        handler.removeCallbacks(reconnect);
        handler.removeCallbacks(quickTimeout);
        handler.removeCallbacks(pairingTimeout);
        if (screen != null) screen.pauseAim();
        mouse.stop();
        showStatus("Mouse mode stopped.");
    }

    void showStatus(String message) {
        if (mouse != null && mouse.connected()) {
            previouslyConnected = true;
            recoveryAttempts = 0;
            handler.removeCallbacks(reconnect);
            quickRequested = false;
            handler.removeCallbacks(quickTimeout);
            lastComputer.remember(mouse.connectedAddress());
        }

        if (screen != null) screen.showStatus(message);
        if (previouslyConnected && resumed && requestedStart && !mouse.connected() && !quickRequested && !mouse.connecting() && recoveryAttempts < 2) {
            handler.removeCallbacks(reconnect);
            handler.postDelayed(reconnect, 500);
        }

        if (quickRequested && mouse != null && mouse.ready() && !mouse.connected()
                && message.startsWith("Mouse ready")) {
            handler.post(this::connectLastComputer);
        }
    }

    private void quickStart() {
        quickRequested = true;
        handler.removeCallbacks(quickTimeout);
        start();
    }

    private void connectLastComputer() {
        if (!quickRequested || !requestedStart || !mouse.ready() || mouse.connected() || mouse.connecting()) return;
        BluetoothDevice device = lastComputer.find(mouse.paired());
        if (device == null) {
            quickRequested = false;
            previouslyConnected = false;
            showStatus("No saved paired computer. Choose a device or make discoverable.");
            return;
        }

        handler.removeCallbacks(quickTimeout);
        handler.postDelayed(quickTimeout, 15000);
        mouse.connect(device);
    }

    private boolean permission() { return BluetoothActivityPermission.permission(activity); }

    private void start() {
        if (adapter == null) { showStatus("Bluetooth is unavailable."); return; }
        if (!permission()) {
            activity.requestPermissions(new String[]{Manifest.permission.BLUETOOTH_CONNECT,Manifest.permission.BLUETOOTH_ADVERTISE},10);
            return;
        }
        if (!adapter.isEnabled()) {
            activity.startActivityForResult(new Intent(BluetoothAdapter.ACTION_REQUEST_ENABLE),11);
            return;
        }
        requestedStart = true;
        if (quickRequested) {
            handler.removeCallbacks(quickTimeout);
            handler.postDelayed(quickTimeout, 30000);
        }
        mouse.start();
        if (quickRequested && mouse.ready()) handler.post(this::connectLastComputer);
    }

    void onRequestPermissionsResult(int request,String[] permissions,int[] result) {
        if (request == 10) {
            if (permission()) start(); else {
                quickRequested = false;
                showStatus("Nearby devices permission is required.");
            }
        }
    }

    void onActivityResult(int request,int result,Intent data) {
        if (request == 11) {
            if (result == Activity.RESULT_OK) start();
            else {
                quickRequested = false;
                showStatus("Bluetooth must be enabled. Retry when ready.");
            }
        }
        if (request == 12) {
            if (result > 0) {
                mouse.allowPairing(true);
                showStatus("Discoverable as " + adapter.getName() + ". Pair from the receiving device.");
                handler.removeCallbacks(pairingTimeout);
                handler.postDelayed(pairingTimeout,result*1000L);
            } else {
                mouse.allowPairing(false);
                if (!mouse.connected()) showStatus("Discoverability not enabled.");
            }
        }
    }

    private void discover() { BluetoothDiscoverabilityRequest.discover(this); }

    void onResume() {
        resumed = true;
        if (screen != null) screen.resumeSensors();
        if (previouslyConnected && requestedStart && !mouse.connected()) handler.postDelayed(reconnect,500);
        if (requestedStart && permission() && adapter != null && adapter.isEnabled() && !mouse.ready()) mouse.start();
    }

    void onStop() {
        resumed = false;
        handler.removeCallbacks(reconnect);
        if (screen != null) screen.suspendSensors();
        else if (mouse != null) mouse.release();
    }

    boolean back() { return screen!=null && screen.back(); }

    void onDestroy() {
        handler.removeCallbacksAndMessages(null);
        if (screen != null) screen.close();
        if (mouse != null) mouse.close();
    }
}
