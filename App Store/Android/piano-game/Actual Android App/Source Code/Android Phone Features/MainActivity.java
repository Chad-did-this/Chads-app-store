package com.pianogame.app;

import android.Manifest;
import android.app.Activity;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.os.Bundle;
import android.view.WindowManager;
import android.webkit.JavascriptInterface;
import android.webkit.PermissionRequest;
import android.webkit.WebChromeClient;
import android.webkit.WebResourceRequest;
import android.webkit.WebResourceResponse;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import com.pianogame.app.audio.NativeMic;
import com.pianogame.app.recording.files.SongFiles;
import com.pianogame.app.web.BundledAssets;
import java.io.IOException;
import java.util.concurrent.atomic.AtomicInteger;

public final class MainActivity extends Activity {

    private static final String URL = BundledAssets.HOME_URL;
    private static final int AUDIO_PERMISSION = 42;

    private final AtomicInteger audioRequest = new AtomicInteger();
    private WebView web;
    private NativeMic mic;
    private SongFiles songs;
    private BundledAssets bundledAssets;
    private boolean permissionPending;
    private boolean wantsMic;
    private int wantedRequest;
    private boolean foreground;
    private boolean destroyed;





    @Override
    public void onCreate(Bundle state) {
        super.onCreate(state);
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        mic = new NativeMic(this);
        try {
            bundledAssets = new BundledAssets(getAssets());
        } catch (IOException error) {
            throw new IllegalStateException("Cannot open bundled app assets", error);
        }
        web = new WebView(this);
        setContentView(web);

        web.setOnApplyWindowInsetsListener((view, insets) -> {
            view.setPadding(
                insets.getSystemWindowInsetLeft(),
                insets.getSystemWindowInsetTop(),
                insets.getSystemWindowInsetRight(),
                insets.getSystemWindowInsetBottom()
            );
            return insets;
        });
        web.requestApplyInsets();

        WebSettings settings = web.getSettings();
        settings.setJavaScriptEnabled(true);
        settings.setDomStorageEnabled(true);
        settings.setAllowFileAccess(false);
        settings.setAllowContentAccess(false);
        settings.setMixedContentMode(WebSettings.MIXED_CONTENT_NEVER_ALLOW);

        web.setWebViewClient(
            new WebViewClient() {
                @Override
                public WebResourceResponse shouldInterceptRequest(
                    WebView view,
                    WebResourceRequest request
                ) {
                    return bundledAssets.open(request.getUrl().toString());
                }





                @Override
                public boolean shouldOverrideUrlLoading(WebView view, WebResourceRequest request) {
                    return !URL.equals(request.getUrl().toString());
                }
            }
        );

        web.setWebChromeClient(
            new WebChromeClient() {
                @Override
                public void onPermissionRequest(PermissionRequest request) {
                    request.deny();
                }
            }
        );
        web.addJavascriptInterface(new AudioBridge(), "AndroidMic");
        songs = new SongFiles(this, web);
        web.addJavascriptInterface(songs, "AndroidSongs");
        web.loadUrl(URL);
    }

    private final class AudioBridge {
        @JavascriptInterface
        public void start() {
            int request = audioRequest.incrementAndGet();
            mic.markStarting();

            runOnUiThread(() -> {
                if (request != audioRequest.get() || destroyed) {
                    return;
                }
                if (!foreground) {
                    mic.fail("Open Piano Game and tap Play to use the microphone.");
                    return;
                }

                wantsMic = true;
                wantedRequest = request;
                if (
                    checkSelfPermission(Manifest.permission.RECORD_AUDIO) ==
                    PackageManager.PERMISSION_GRANTED
                ) {
                    mic.start();
                } else if (!permissionPending) {
                    permissionPending = true;
                    requestPermissions(
                        new String[] { Manifest.permission.RECORD_AUDIO },
                        AUDIO_PERMISSION
                    );
                }
            });
        }





        @JavascriptInterface
        public String status() {
            return mic.status();
        }





        @JavascriptInterface
        public String frame() {
            return mic.frame();
        }





        @JavascriptInterface
        public void stop() {
            int request = audioRequest.incrementAndGet();
            mic.stop();
            runOnUiThread(() -> {
                if (request == audioRequest.get()) {
                    wantsMic = false;
                }
            });
        }
    }





    @Override
    public void onRequestPermissionsResult(int code, String[] permissions, int[] results) {
        super.onRequestPermissionsResult(code, permissions, results);
        if (code != AUDIO_PERMISSION) {
            return;
        }
        permissionPending = false;
        if (!wantsMic || !foreground || destroyed || wantedRequest != audioRequest.get()) {
            return;
        }

        if (results.length > 0 && results[0] == PackageManager.PERMISSION_GRANTED) {
            mic.start();
        } else {
            wantsMic = false;
            mic.fail("Permission denied. Allow microphone access in Android settings.");
        }
    }





    @Override
    protected void onActivityResult(int request, int result, Intent data) {
        super.onActivityResult(request, result, data);
        songs.onActivityResult(request, result, data);
    }





    @Override
    protected void onStart() {
        super.onStart();
        foreground = true;
    }





    @Override
    protected void onStop() {
        foreground = false;
        wantsMic = false;
        audioRequest.incrementAndGet();
        mic.stop();
        if (web != null) {
            web.evaluateJavascript(
                "if (typeof starting !== 'undefined' && (starting || mic)) " +
                    "audioInterrupted('Recording stopped. Tap Play to restart.');" +
                    "if (typeof ModernPractice !== 'undefined') ModernPractice.background();" +
                    "if (typeof SongBook !== 'undefined') SongBook.background();" +
                    "if (typeof MicrophoneTest !== 'undefined') MicrophoneTest.background();",
                null
            );
        }
        super.onStop();
    }





    @Override
    protected void onPause() {
        if (web != null) {
            web.onPause();
        }
        super.onPause();
    }





    @Override
    protected void onResume() {
        super.onResume();
        if (web != null) {
            web.onResume();
        }
    }





    @Override
    protected void onDestroy() {
        destroyed = true;
        foreground = false;
        wantsMic = false;
        audioRequest.incrementAndGet();
        mic.destroy();
        songs.destroy();
        if (web != null) {
            web.removeJavascriptInterface("AndroidMic");
            web.removeJavascriptInterface("AndroidSongs");
            web.destroy();
            web = null;
        }
        super.onDestroy();
    }
}
