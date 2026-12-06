package com.chad.htmlrunner.browser;

import android.net.Uri;
import android.webkit.WebResourceError;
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
import java.util.concurrent.Executor;
import java.util.concurrent.RejectedExecutionException;
import org.json.JSONArray;
import org.json.JSONException;

public final class LocalHttpsOrigin extends WebViewClient {
    private final File root;
    private final WebsiteProblems problems;
    private final Executor checker;
    private final String host = UUID.randomUUID().toString() + ".appassets.androidplatform.net";

    public LocalHttpsOrigin(File root, WebsiteProblems problems, Executor checker) {
        this.root = root;
        this.problems = problems;
        this.checker = checker;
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
        return request.isForMainFrame() && !owns(request.getUrl());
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
            File file = localFile(uri);
            if (!file.isFile()) {
                missing(uri);
                return error(404, "Local file not imported");
            }

            String mime = mimeType(file.getName());
            String encoding = mime.startsWith("text/") || mime.equals("application/javascript")
                || mime.equals("application/json") || mime.equals("image/svg+xml") ? "UTF-8" : null;

            return new WebResourceResponse(mime, encoding, 200, "OK",
                Collections.singletonMap("Cache-Control", "no-store"), new FileInputStream(file));
        } catch (SecurityException invalid) {
            problems.record("Blocked local file path: " + uri.getPath());
            return error(403, "Forbidden");
        } catch (IOException | IllegalArgumentException failure) {
            problems.record("Could not read local file: " + uri.getPath());
            return error(404, "Local file could not be read");
        }
    }

    @Override
    public void onPageFinished(WebView view, String url) {
        if (problems.isClosed() || !owns(Uri.parse(url))) return;

        String inspect = "(function(){var result=[];var nodes=document.querySelectorAll('script[src],link[href]');"
            + "for(var i=0;i<nodes.length&&result.length<5000;i++){var node=nodes[i];"
            + "if(node.tagName==='LINK'&&!/(^|\\s)stylesheet(\\s|$)/i.test(node.rel))continue;"
            + "result.push(node.tagName==='SCRIPT'?node.src:node.href);}return result;})()";

        view.evaluateJavascript(inspect, result -> {
            if (problems.isClosed()) return;
            try {
                checker.execute(() -> verifyLinkedFiles(result));
            } catch (RejectedExecutionException stopped) {
                if (!problems.isClosed()) problems.record("Linked-file check could not start.");
            }
        });
    }

    private void verifyLinkedFiles(String result) {
        if (result == null || result.length() > 512 * 1024 || problems.isClosed()) return;

        try {
            JSONArray references = new JSONArray(result);
            for (int index = 0; index < references.length(); index++) {
                if (problems.isClosed() || Thread.currentThread().isInterrupted()) return;
                Uri uri = Uri.parse(references.getString(index));
                if (owns(uri) && !localFile(uri).isFile()) missing(uri);
            }
        } catch (JSONException invalid) {
            problems.record("Could not inspect the page's linked files.");
        } catch (IOException | SecurityException | IllegalArgumentException failure) {
            problems.record("Could not verify a linked local file: " + failure.getMessage());
        }
    }

    @Override
    public void onReceivedError(WebView view, WebResourceRequest request, WebResourceError error) {
        Uri uri = request.getUrl();
        String location = owns(uri) ? uri.getPath() : uri.getHost() + uri.getPath();
        problems.record("Could not load " + location + ": " + error.getDescription());
    }

    private File localFile(Uri uri) throws IOException {
        File file = root;

        for (String part : uri.getPathSegments()) {
            if (part.equals(".") || part.equals("..") || part.contains("/") || part.contains("\\"))
                throw new SecurityException("Path outside the selected project");
            file = new File(file, part);
        }

        if (file.isDirectory()) file = new File(file, "index.html");
        if (!file.getCanonicalPath().startsWith(root.getCanonicalPath() + File.separator))
            throw new SecurityException("Path outside the selected project");

        return file;
    }

    private void missing(Uri uri) {
        problems.record("File not imported: " + uri.getPath()
            + "\nOpen the complete website folder, including its scripts and styles.");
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
