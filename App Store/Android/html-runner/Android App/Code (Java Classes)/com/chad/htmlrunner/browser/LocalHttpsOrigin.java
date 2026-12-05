package com.chad.htmlrunner.browser;

import android.net.Uri;
import android.webkit.WebResourceRequest;
import android.webkit.WebResourceResponse;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import java.io.ByteArrayInputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.IOException;
import java.util.Collections;
import java.util.Locale;
import java.util.UUID;

public final class LocalHttpsOrigin extends WebViewClient {
    private final File root;
    private final String host = UUID.randomUUID().toString() + ".appassets.androidplatform.net";

    public LocalHttpsOrigin(File root) {
        this.root = root;
    }





    public boolean owns(Uri uri) {
        return uri != null && "https".equals(uri.getScheme()) && host.equals(uri.getHost())
            && (uri.getPort() == -1 || uri.getPort() == 443) && uri.getUserInfo() == null;
    }

    public String url(String relative) {
        Uri.Builder builder = new Uri.Builder().scheme("https").authority(host);
        for (String part : relative.split("/")) builder.appendPath(part);
        return builder.build().toString();
    }





    @Override
    public boolean shouldOverrideUrlLoading(WebView view, WebResourceRequest request) {
        if (!request.isForMainFrame()) return false;
        return !owns(request.getUrl());
    }





    @Override
    public WebResourceResponse shouldInterceptRequest(WebView view, WebResourceRequest request) {
        Uri uri = request.getUrl();
        if (!owns(uri)) {
            if ("https".equals(uri.getScheme()) && uri.getHost() != null
                && !uri.getHost().endsWith(".appassets.androidplatform.net")) return null;
            return error(403, "Forbidden");
        }
        if (!"GET".equals(request.getMethod())) return error(405, "Method Not Allowed");
        try {
            File file = root;
            for (String part : uri.getPathSegments()) {
                if (part.equals(".") || part.equals("..") || part.contains("/") || part.contains("\\"))
                    return error(403, "Forbidden");
                file = new File(file, part);
            }
            if (file.isDirectory()) file = new File(file, "index.html");
            if (!file.getCanonicalPath().startsWith(root.getCanonicalPath() + File.separator))
                return error(403, "Forbidden");
            if (!file.isFile()) return error(404, "Not Found");
            String mime = mimeType(file.getName());
            String encoding = mime.startsWith("text/") || mime.equals("application/javascript")
                || mime.equals("application/json") || mime.equals("image/svg+xml") ? "UTF-8" : null;
            return new WebResourceResponse(mime, encoding, 200, "OK",
                Collections.singletonMap("Cache-Control", "no-store"), new FileInputStream(file));
        } catch (IOException | IllegalArgumentException e) {
            return error(404, "Not Found");
        }
    }





    private static WebResourceResponse error(int code, String message) {
        return new WebResourceResponse("text/plain", "UTF-8", code, message,
            Collections.singletonMap("Cache-Control", "no-store"),
            new ByteArrayInputStream(message.getBytes(java.nio.charset.StandardCharsets.UTF_8)));
    }

    private static String mimeType(String name) {
        String lower = name.toLowerCase(Locale.ROOT);
        if (lower.endsWith(".html") || lower.endsWith(".htm")) return "text/html";
        if (lower.endsWith(".js") || lower.endsWith(".mjs")) return "application/javascript";
        if (lower.endsWith(".css")) return "text/css";
        if (lower.endsWith(".json") || lower.endsWith(".map")) return "application/json";
        if (lower.endsWith(".wasm")) return "application/wasm";
        if (lower.endsWith(".svg")) return "image/svg+xml";
        if (lower.endsWith(".woff2")) return "font/woff2";
        if (lower.endsWith(".woff")) return "font/woff";
        int dot = lower.lastIndexOf('.');
        String mime = dot < 0 ? null : android.webkit.MimeTypeMap.getSingleton().getMimeTypeFromExtension(lower.substring(dot + 1));
        return mime == null ? "application/octet-stream" : mime;
    }
}
