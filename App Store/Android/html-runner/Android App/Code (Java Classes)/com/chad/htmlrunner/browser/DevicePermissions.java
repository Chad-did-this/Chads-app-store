package com.chad.htmlrunner.browser;

import android.Manifest;
import android.app.Activity;
import android.app.AlertDialog;
import android.content.pm.PackageManager;
import android.net.Uri;
import android.webkit.GeolocationPermissions;
import android.webkit.PermissionRequest;
import android.webkit.WebView;
import java.util.ArrayList;
import java.util.List;

public final class DevicePermissions {
    public static final int REQUEST = 41;
    private final Activity activity;
    private final WebView web;
    private final LocalHttpsOrigin origin;
    private PermissionRequest pending;
    private GeolocationPermissions.Callback location;
    private String locationOrigin;
    private boolean busy;

    public DevicePermissions(Activity activity, WebView web, LocalHttpsOrigin origin) {
        this.activity = activity;
        this.web = web;
        this.origin = origin;
    }





    private boolean trusted(Uri requestOrigin) {
        return origin.owns(requestOrigin) && web.getUrl() != null && origin.owns(Uri.parse(web.getUrl()));
    }

    public void media(PermissionRequest request) {
        if (busy || !trusted(request.getOrigin())) { request.deny(); return; }
        List<String> permissions = new ArrayList<>();
        for (String resource : request.getResources()) {
            String permission;
            if (PermissionRequest.RESOURCE_VIDEO_CAPTURE.equals(resource)) permission = Manifest.permission.CAMERA;
            else if (PermissionRequest.RESOURCE_AUDIO_CAPTURE.equals(resource)) permission = Manifest.permission.RECORD_AUDIO;
            else { request.deny(); return; }
            if (activity.checkSelfPermission(permission) != PackageManager.PERMISSION_GRANTED) permissions.add(permission);
        }
        busy = true;
        pending = request;
        new AlertDialog.Builder(activity).setTitle("Allow this local website?")
            .setMessage("The selected HTML is requesting camera or microphone access. Only allow files you trust.")
            .setPositiveButton("Allow", (dialog, which) -> {
                if (pending != request) return;
                if (permissions.isEmpty()) finish();
                else activity.requestPermissions(permissions.toArray(new String[0]), REQUEST);
            })
            .setNegativeButton("Deny", (dialog, which) -> cancel())
            .setOnCancelListener(dialog -> cancel()).show();
    }





    public void geolocation(String requestedOrigin, GeolocationPermissions.Callback callback) {
        if (busy || !trusted(Uri.parse(requestedOrigin))) { callback.invoke(requestedOrigin, false, false); return; }
        busy = true;
        location = callback;
        locationOrigin = requestedOrigin;
        new AlertDialog.Builder(activity).setTitle("Allow location?")
            .setMessage("Share your current location with this local website?")
            .setPositiveButton("Allow", (dialog, which) -> {
                if (location != callback) return;
                if (hasLocation()) finish();
                else activity.requestPermissions(new String[]{Manifest.permission.ACCESS_FINE_LOCATION,
                    Manifest.permission.ACCESS_COARSE_LOCATION}, REQUEST);
            }).setNegativeButton("Deny", (dialog, which) -> cancel())
            .setOnCancelListener(dialog -> cancel()).show();
    }

    private boolean hasLocation() {
        return activity.checkSelfPermission(Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED
            || activity.checkSelfPermission(Manifest.permission.ACCESS_COARSE_LOCATION) == PackageManager.PERMISSION_GRANTED;
    }





    public void finish() {
        if (pending != null) {
            PermissionRequest request = pending;
            pending = null;
            boolean granted = trusted(request.getOrigin());
            for (String resource : request.getResources()) {
                String permission = PermissionRequest.RESOURCE_VIDEO_CAPTURE.equals(resource)
                    ? Manifest.permission.CAMERA : Manifest.permission.RECORD_AUDIO;
                granted &= activity.checkSelfPermission(permission) == PackageManager.PERMISSION_GRANTED;
            }
            if (granted) request.grant(request.getResources()); else request.deny();
        }
        if (location != null) {
            location.invoke(locationOrigin, trusted(Uri.parse(locationOrigin)) && hasLocation(), false);
            location = null;
        }
        busy = false;
    }

    public void canceled(PermissionRequest request) {
        if (pending == request) { pending = null; busy = false; }
    }

    public void cancel() {
        if (pending != null) { pending.deny(); pending = null; }
        if (location != null) { location.invoke(locationOrigin, false, false); location = null; }
        busy = false;
    }
}
