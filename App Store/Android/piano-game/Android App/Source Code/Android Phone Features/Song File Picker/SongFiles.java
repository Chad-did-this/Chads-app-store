package com.pianogame.app.recording.files;

import android.app.Activity;
import android.content.Intent;
import android.net.Uri;
import android.webkit.JavascriptInterface;
import android.webkit.WebView;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import org.json.JSONException;
import org.json.JSONObject;

public final class SongFiles {

    private static final int OPEN = 43;
    private static final int SAVE = 44;
    private static final int MAX_BYTES = 1000000;

    private final Activity activity;
    private final WebView web;
    private final ExecutorService worker = Executors.newSingleThreadExecutor();
    private String pendingText;
    private String pendingRequestId;
    private boolean choosing;
    private volatile boolean destroyed;





    public SongFiles(Activity activity, WebView web) {
        this.activity = activity;
        this.web = web;
    }





    @JavascriptInterface
    public void load(String requestId) {
        activity.runOnUiThread(() -> choose(OPEN, null, requestId));
    }





    @JavascriptInterface
    public void save(String text, String requestId) {
        if (text == null || text.getBytes(StandardCharsets.UTF_8).length > MAX_BYTES) {
            result(requestId, "error", "Song TXT must be smaller than 1 MB.");
            return;
        }
        activity.runOnUiThread(() -> choose(SAVE, text, requestId));
    }





    private void choose(int request, String text, String requestId) {
        if (destroyed) {
            return;
        }
        if (choosing) {
            result(requestId, "error", "A file picker is already open. Finish it first.");
            return;
        }
        choosing = true;
        pendingText = text;
        pendingRequestId = requestId;
        Intent intent = new Intent(
            request == OPEN ? Intent.ACTION_OPEN_DOCUMENT : Intent.ACTION_CREATE_DOCUMENT
        );
        intent.addCategory(Intent.CATEGORY_OPENABLE);
        intent.setType("text/plain");
        if (request == SAVE) {
            intent.putExtra(Intent.EXTRA_TITLE, "piano-song.txt");
        }
        try {
            activity.startActivityForResult(intent, request);
        } catch (RuntimeException error) {
            choosing = false;
            pendingText = null;
            pendingRequestId = null;
            result(requestId, "error", "Unable to open the Android file picker.");
        }
    }





    public boolean onActivityResult(int request, int code, Intent data) {
        if (request != OPEN && request != SAVE) {
            return false;
        }
        if (!choosing || destroyed) {
            return true;
        }
        choosing = false;
        String text = pendingText;
        String requestId = pendingRequestId;
        pendingText = null;
        pendingRequestId = null;
        Uri uri = data == null ? null : data.getData();
        if (code != Activity.RESULT_OK || uri == null) {
            result(requestId, "cancelled", true);
            return true;
        }
        worker.execute(() -> {
            try {
                if (request == OPEN) {
                    result(requestId, "text", read(uri));
                } else if (text != null) {
                    try (
                        OutputStream output = activity
                            .getContentResolver()
                            .openOutputStream(uri, "wt")
                    ) {
                        if (output == null) {
                            throw new IOException("Cannot open the selected file.");
                        }
                        output.write(text.getBytes(StandardCharsets.UTF_8));
                    }
                    result(requestId, "saved", true);
                }
            } catch (IOException | RuntimeException error) {
                result(
                    requestId,
                    "error",
                    "Could not read or save this song TXT. Choose another file."
                );
            }
        });
        return true;
    }





    private String read(Uri uri) throws IOException {
        try (
            InputStream input = activity.getContentResolver().openInputStream(uri);
            ByteArrayOutputStream bytes = new ByteArrayOutputStream()
        ) {
            if (input == null) {
                throw new IOException("Cannot open the selected file.");
            }
            byte[] buffer = new byte[8192];
            int count;
            while ((count = input.read(buffer)) != -1) {
                if (bytes.size() + count > MAX_BYTES) {
                    throw new IOException("Song is too large.");
                }
                bytes.write(buffer, 0, count);
            }
            return new String(bytes.toByteArray(), StandardCharsets.UTF_8);
        }
    }





    private void result(String requestId, String key, Object value) {
        JSONObject result = new JSONObject();
        try {
            result.put(key, value);
            result.put("requestId", requestId);
        } catch (JSONException error) {
            return;
        }
        activity.runOnUiThread(() -> {
            if (!destroyed) {
                web.evaluateJavascript(
                    "window.dispatchEvent(new CustomEvent('piano-song-file',{detail:" +
                        result +
                        "}));",
                    null
                );
            }
        });
    }





    public void destroy() {
        destroyed = true;
        pendingText = null;
        pendingRequestId = null;
        worker.shutdownNow();
    }
}
