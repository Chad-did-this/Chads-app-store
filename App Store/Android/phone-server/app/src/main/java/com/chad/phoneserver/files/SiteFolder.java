package com.chad.phoneserver.files;

import android.content.Context;
import android.net.Uri;
import androidx.documentfile.provider.DocumentFile;
import java.io.*;
import java.net.URLDecoder;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.util.*;

public final class SiteFolder {
    private final Context context;
    private final DocumentFile root;

    public SiteFolder(Context context, String folder) {
        this.context = context;
        this.root = folder == null || folder.isEmpty() ? null : DocumentFile.fromTreeUri(context, Uri.parse(folder));
        if (folder != null && !folder.isEmpty() && (root == null || !root.isDirectory() || !root.canRead())) throw new IllegalArgumentException("Selected folder is no longer readable. Choose it again.");
    }

    public boolean hasFolder() {
        return root != null;
    }

    public static List<String> segments(String path) throws Exception {
        if (!path.startsWith("/") || path.length() > 4096) throw new IllegalArgumentException();
        List<String> result = new ArrayList<>();
        for (String raw : path.split("/", -1)) {
            if (raw.isEmpty()) continue;
            String name = URLDecoder.decode(raw.replace("+", "%2B"), "UTF-8");
            if (name.equals(".") || name.equals("..") || name.indexOf('/') >= 0 || name.indexOf('\\') >= 0 || name.indexOf(0) >= 0 || name.startsWith(".")) throw new IllegalArgumentException();
            for (int i=0;i<name.length();i++) if (Character.isISOControl(name.charAt(i))) throw new IllegalArgumentException();
            if (result.size() >= 24) throw new IllegalArgumentException();
            result.add(name);
        }
        return result;
    }

    public DocumentFile find(List<String> parts) {
        DocumentFile item = root;
        for (String part : parts) {
            if (item == null || !item.isDirectory()) return null;
            item = item.findFile(part);
        }
        return item;
    }

    public InputStream open(DocumentFile file) throws IOException {
        InputStream input = context.getContentResolver().openInputStream(file.getUri());
        if (input == null) throw new FileNotFoundException();
        return input;
    }

    public static String html(String value) {
        return value.replace("&","&amp;").replace("<","&lt;").replace(">","&gt;").replace("\"","&quot;").replace("'","&#39;");
    }

    public static String encode(String name) {
        return URLEncoder.encode(name, StandardCharsets.UTF_8).replace("+","%20");
    }

    public String listing(DocumentFile folder, List<String> parts) {
        StringBuilder out = new StringBuilder("<!doctype html><html><head><meta charset=\"utf-8\"><meta name=\"viewport\" content=\"width=device-width,initial-scale=1\"><title>Phone Server</title></head><body><h1>Phone Server</h1><p>Read-only folder</p><ul>");
        if (!parts.isEmpty()) out.append("<li><a href=\"../\">Parent folder</a></li>");
        DocumentFile[] items = folder.listFiles();
        Arrays.sort(items, Comparator.comparing(a -> String.valueOf(a.getName()), String.CASE_INSENSITIVE_ORDER));
        int count=0;
        for (DocumentFile item : items) {
            String name=item.getName();
            if (name==null || name.startsWith(".") || (!item.isDirectory() && !item.isFile())) continue;
            if (++count>1000) { out.append("<li>Listing limited to 1000 entries.</li>"); break; }
            String suffix=item.isDirectory()?"/":"";
            out.append("<li><a href=\"").append(encode(name)).append(suffix).append("\">").append(html(name)).append(suffix).append("</a></li>");
        }
        return out.append("</ul></body></html>").toString();
    }

    public static String mime(String name) {
        String lower = name == null ? "" : name.toLowerCase(Locale.ROOT);
        if (lower.endsWith(".html") || lower.endsWith(".htm")) return "text/html; charset=utf-8";
        if (lower.endsWith(".css")) return "text/css; charset=utf-8";
        if (lower.endsWith(".js") || lower.endsWith(".mjs")) return "text/javascript; charset=utf-8";
        if (lower.endsWith(".json") || lower.endsWith(".map")) return "application/json";
        if (lower.endsWith(".svg")) return "image/svg+xml";
        if (lower.endsWith(".wasm")) return "application/wasm";
        if (lower.endsWith(".txt")) return "text/plain; charset=utf-8";
        int dot=lower.lastIndexOf('.');
        String type=dot<0?null:android.webkit.MimeTypeMap.getSingleton().getMimeTypeFromExtension(lower.substring(dot+1));
        return type==null?"application/octet-stream":type;
    }
}
