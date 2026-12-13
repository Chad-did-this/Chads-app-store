package com.chad.usbterminal;

import android.app.Activity;
import android.app.PendingIntent;
import android.content.*;
import android.graphics.Typeface;
import android.hardware.usb.*;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.view.Gravity;
import android.view.View;
import android.view.WindowInsets;
import android.widget.*;
import com.chad.usbterminal.usb.CdcPort;
import com.chad.usbterminal.usb.SerialSession;
import com.chad.usbterminal.terminal.TerminalBuffer;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;

public final class MainActivity extends Activity {
    private static final String PERMISSION = "com.chad.usbterminal.USB_PERMISSION";
    private static final int SAVE = 10;
    private final TerminalBuffer buffer = new TerminalBuffer();
    private final ArrayList<UsbDevice> devices = new ArrayList<>();
    private UsbManager manager;
    private UsbDevice pending;
    private int pendingBaud;
    private SerialSession session;
    private boolean ready;
    private int generation;
    private Spinner selector, baud, ending;
    private TextView status, log;
    private ScrollView scroll;
    private EditText input;
    private Button send, connect;
    private boolean registered;

    private final BroadcastReceiver permissionReceiver = new BroadcastReceiver() {
        @Override public void onReceive(Context context, Intent intent) {
            if (!PERMISSION.equals(intent.getAction()) || pending == null) return;
            UsbDevice device = Build.VERSION.SDK_INT >= 33
                    ? intent.getParcelableExtra(UsbManager.EXTRA_DEVICE, UsbDevice.class)
                    : intent.getParcelableExtra(UsbManager.EXTRA_DEVICE);
            if (device == null || !pending.getDeviceName().equals(device.getDeviceName())) return;
            UsbDevice requested = pending;
            pending = null;
            if (intent.getBooleanExtra(UsbManager.EXTRA_PERMISSION_GRANTED, false)
                    && manager.hasPermission(requested)) start(requested, pendingBaud);
            else setStatus("USB permission denied");
        }
    };

    @Override public void onCreate(Bundle saved) {
        super.onCreate(saved);
        manager = (UsbManager) getSystemService(USB_SERVICE);
        makeScreen();
        IntentFilter filter = new IntentFilter(PERMISSION);
        if (Build.VERSION.SDK_INT >= 33)
            registerReceiver(permissionReceiver, filter, Context.RECEIVER_NOT_EXPORTED);
        else registerReceiver(permissionReceiver, filter);
        registered = true;
        refresh();
    }

    private int dp(int value) {
        return Math.round(value * getResources().getDisplayMetrics().density);
    }

    private Button button(String title, View.OnClickListener action) {
        Button button = new Button(this);
        button.setText(title);
        button.setAllCaps(false);
        button.setOnClickListener(action);
        return button;
    }

    private Spinner spinner(String[] labels) {
        Spinner spinner = new Spinner(this);
        ArrayAdapter<String> adapter = new ArrayAdapter<>(this,
                android.R.layout.simple_spinner_dropdown_item, labels);
        spinner.setAdapter(adapter);
        return spinner;
    }

    private LinearLayout row() {
        LinearLayout row = new LinearLayout(this);
        row.setGravity(Gravity.CENTER_VERTICAL);
        return row;
    }

    private void makeScreen() {
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setPadding(dp(12), dp(8), dp(12), dp(8));
        root.setOnApplyWindowInsetsListener((view, insets) -> {
            if (Build.VERSION.SDK_INT >= 30) {
                android.graphics.Insets bars = insets.getInsets(WindowInsets.Type.systemBars()
                        | WindowInsets.Type.displayCutout() | WindowInsets.Type.ime());
                view.setPadding(dp(12) + bars.left, dp(8) + bars.top,
                        dp(12) + bars.right, dp(8) + bars.bottom);
            }
            return insets;
        });
        TextView title = new TextView(this);
        title.setText("USB Terminal");
        title.setTextSize(24);
        root.addView(title);
        status = new TextView(this);
        root.addView(status);

        LinearLayout devicesRow = row();
        selector = new Spinner(this);
        devicesRow.addView(selector, new LinearLayout.LayoutParams(0, dp(48), 1));
        devicesRow.addView(button("Refresh", v -> refresh()));
        root.addView(devicesRow);

        LinearLayout options = row();
        baud = spinner(new String[]{"9600", "19200", "38400", "57600", "115200", "230400", "460800", "921600"});
        baud.setSelection(4);
        options.addView(baud, new LinearLayout.LayoutParams(0, dp(48), 1));
        ending = spinner(new String[]{"LF", "CRLF", "CR", "None"});
        options.addView(ending, new LinearLayout.LayoutParams(0, dp(48), 1));
        connect = button("Connect", v -> {
            if (session != null || pending != null) disconnect();
            else requestConnection();
        });
        options.addView(connect);
        root.addView(options);

        scroll = new ScrollView(this);
        log = new TextView(this);
        log.setTextIsSelectable(true);
        log.setTypeface(Typeface.MONOSPACE);
        log.setTextSize(13);
        log.setPadding(dp(8), dp(8), dp(8), dp(8));
        log.setBackgroundColor(0xfff0f2f4);
        log.setTextColor(0xff17212b);
        scroll.addView(log);
        root.addView(scroll, new LinearLayout.LayoutParams(-1, 0, 1));

        LinearLayout command = row();
        input = new EditText(this);
        input.setHint("Enter text");
        input.setSingleLine(true);
        command.addView(input, new LinearLayout.LayoutParams(0, -2, 1));
        send = button("Send", v -> send());
        command.addView(send);
        root.addView(command);
        input.setOnEditorActionListener((v, id, event) -> { send(); return true; });

        LinearLayout tools = row();
        tools.addView(button("Clear", v -> render(buffer.clear())));
        tools.addView(button("Copy", v -> {
            android.content.ClipboardManager clipboard =
                    (android.content.ClipboardManager) getSystemService(CLIPBOARD_SERVICE);
            clipboard.setPrimaryClip(ClipData.newPlainText("Serial log", buffer.contents()));
        }));
        tools.addView(button("Save log", v -> {
            Intent intent = new Intent(Intent.ACTION_CREATE_DOCUMENT);
            intent.setType("text/plain");
            intent.addCategory(Intent.CATEGORY_OPENABLE);
            intent.putExtra(Intent.EXTRA_TITLE, "usb-terminal-log.txt");
            startActivityForResult(intent, SAVE);
        }));
        root.addView(tools);
        setContentView(root);
        setStatus("Disconnected");
    }

    private void refresh() {
        if (session != null || pending != null) return;
        devices.clear();
        ArrayList<String> names = new ArrayList<>();
        for (UsbDevice device : manager.getDeviceList().values()) {
            if (!CdcPort.supports(device)) continue;
            devices.add(device);
            names.add((device.getProductName() == null ? "USB serial" : device.getProductName())
                    + String.format(" (%04X:%04X)", device.getVendorId(), device.getProductId()));
        }
        if (names.isEmpty()) names.add("No supported USB device");
        selector.setAdapter(new ArrayAdapter<>(this,
                android.R.layout.simple_spinner_dropdown_item, names));
        setStatus(devices.isEmpty() ? "Plug in a CDC USB serial device, then Refresh" : "Select device and Connect");
    }

    private void requestConnection() {
        int index = selector.getSelectedItemPosition();
        if (index < 0 || index >= devices.size()) return;
        UsbDevice device = devices.get(index);
        if (!manager.getDeviceList().containsKey(device.getDeviceName())) { refresh(); return; }
        int rate = Integer.parseInt(baud.getSelectedItem().toString());
        if (manager.hasPermission(device)) {
            start(device, rate);
            return;
        }
        pending = device;
        pendingBaud = rate;
        Intent intent = new Intent(PERMISSION).setPackage(getPackageName());
        PendingIntent result = PendingIntent.getBroadcast(this, ++generation, intent,
                PendingIntent.FLAG_ONE_SHOT | PendingIntent.FLAG_MUTABLE);
        setStatus("Waiting for USB permission");
        try { manager.requestPermission(device, result); }
        catch (RuntimeException error) { pending = null; setStatus("USB permission request failed"); }
    }

    private void start(UsbDevice device, int rate) {
        int token = ++generation;
        ready = false;
        buffer.resetDecoder();
        session = new SerialSession(manager, device, rate, new SerialSession.Listener() {
            @Override public void connected() {
                if (token != generation) return;
                ready = true;
                setStatus("Connected — " + rate + " baud");
            }
            @Override public void received(byte[] bytes) {
                if (token == generation) render(buffer.append(bytes));
            }
            @Override public void ended(String reason) {
                if (token != generation) return;
                session = null;
                ready = false;
                setStatus(reason);
            }
        });
        setStatus("Connecting");
        session.start();
    }

    private void send() {
        if (!ready || session == null) return;
        String[] endings = {"\n", "\r\n", "\r", ""};
        String value = input.getText().toString();
        if (session.send(value + endings[ending.getSelectedItemPosition()])) {
            render(buffer.appendText("\n> " + value + "\n"));
            input.setText("");
        } else Toast.makeText(this, "Message too long or USB busy", Toast.LENGTH_SHORT).show();
    }

    private void render(String value) {
        log.setText(value);
        scroll.post(() -> scroll.fullScroll(View.FOCUS_DOWN));
    }

    private void setStatus(String message) {
        status.setText(message);
        boolean busy = session != null || pending != null;
        connect.setText(busy ? "Disconnect" : "Connect");
        connect.setEnabled(busy || !devices.isEmpty());
        selector.setEnabled(!busy);
        baud.setEnabled(!busy);
        send.setEnabled(ready);
    }

    private void disconnect() {
        ++generation;
        pending = null;
        ready = false;
        if (session != null) session.close();
        session = null;
        setStatus("Disconnected");
    }

    @Override protected void onActivityResult(int request, int result, Intent data) {
        super.onActivityResult(request, result, data);
        if (request != SAVE || result != RESULT_OK || data == null) return;
        Uri uri = data.getData();
        if (uri == null) return;
        try (OutputStream stream = getContentResolver().openOutputStream(uri, "wt")) {
            if (stream == null) throw new java.io.IOException("File unavailable");
            stream.write(buffer.contents().getBytes(StandardCharsets.UTF_8));
            Toast.makeText(this, "Log saved", Toast.LENGTH_SHORT).show();
        } catch (Exception error) {
            Toast.makeText(this, "Could not save log", Toast.LENGTH_LONG).show();
        }
    }

    @Override protected void onDestroy() {
        disconnect();
        if (registered) unregisterReceiver(permissionReceiver);
        super.onDestroy();
    }
}
