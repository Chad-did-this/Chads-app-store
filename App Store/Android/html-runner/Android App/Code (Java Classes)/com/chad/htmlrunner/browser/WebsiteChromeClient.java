package com.chad.htmlrunner.browser;

import android.app.Activity;
import android.content.Intent;
import android.net.Uri;
import android.webkit.GeolocationPermissions;
import android.webkit.PermissionRequest;
import android.webkit.ValueCallback;
import android.webkit.WebChromeClient;
import android.webkit.WebView;

public final class WebsiteChromeClient extends WebChromeClient {
    public static final int PICK = 43;
    private final Activity activity;
    private final DevicePermissions permissions;
    private final LocalHttpsOrigin origin;
    private ValueCallback<Uri[]> chooser;

    public WebsiteChromeClient(Activity activity, DevicePermissions permissions, LocalHttpsOrigin origin) {
        this.activity = activity;
        this.permissions = permissions;
        this.origin = origin;
    }

    @Override
    public void onPermissionRequest(PermissionRequest request) {
        activity.runOnUiThread(() -> permissions.media(request));
    }

    @Override
    public void onPermissionRequestCanceled(PermissionRequest request) {
        activity.runOnUiThread(() -> permissions.canceled(request));
    }

    @Override
    public void onGeolocationPermissionsShowPrompt(String requestedOrigin, GeolocationPermissions.Callback callback) {
        permissions.geolocation(requestedOrigin, callback);
    }

    @Override
    public boolean onShowFileChooser(WebView web, ValueCallback<Uri[]> callback, FileChooserParams params) {
        if (web.getUrl() == null || !origin.owns(Uri.parse(web.getUrl()))) {
            callback.onReceiveValue(null);
            return true;
        }
        close();
        chooser = callback;
        try { activity.startActivityForResult(params.createIntent(), PICK); }
        catch (Exception e) { close(); }
        return true;
    }

    public void result(int resultCode, Intent data) {
        if (chooser == null) return;
        ValueCallback<Uri[]> callback = chooser;
        chooser = null;
        callback.onReceiveValue(FileChooserParams.parseResult(resultCode, data));
    }

    public void close() {
        if (chooser != null) { chooser.onReceiveValue(null); chooser = null; }
    }
}
