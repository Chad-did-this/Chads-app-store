package com.pianogame.app.web;

import android.content.res.AssetManager;
import android.webkit.WebResourceResponse;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.Reader;
import java.net.URI;
import java.net.URISyntaxException;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.Map;
import java.util.Set;
import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

public final class BundledAssets {

    public static final String ROOT = "https://appassets.androidplatform.net/game/";
    public static final String HOME_URL = ROOT + "index.html";

    private final AssetManager assets;
    private final Map<String, String> files = new HashMap<>();





    public BundledAssets(AssetManager assets) throws IOException {
        this.assets = assets;
        files.put("index.html", "text/html");
        files.put("App Startup and Navigation/bootstrap.js", "application/javascript");
        files.put("App Startup and Navigation/bundle.json", "application/json");
        StringBuilder text = new StringBuilder();
        try (
            Reader reader = new InputStreamReader(
                assets.open("App Startup and Navigation/bundle.json"),
                StandardCharsets.UTF_8
            )
        ) {
            char[] buffer = new char[2048];
            int count;
            while ((count = reader.read(buffer)) != -1) {
                text.append(buffer, 0, count);
            }
        }
        try {
            JSONObject bundle = new JSONObject(text.toString());
            register(bundle.getJSONArray("styles"), "text/css", ".css");
            register(bundle.getJSONArray("screens"), "text/html", ".html");
            register(bundle.getJSONArray("scripts"), "application/javascript", ".js");
        } catch (JSONException error) {
            throw new IOException("Invalid bundled asset manifest", error);
        }
    }





    private void register(JSONArray paths, String type, String extension)
        throws JSONException, IOException
    {
        for (int index = 0; index < paths.length(); index++) {
            String path = paths.getString(index);
            if (
                path.startsWith("/") ||
                path.contains("..") ||
                path.contains(":") ||
                path.contains("\\") ||
                path.contains("?") ||
                path.contains("#") ||
                !path.endsWith(extension)
            ) {
                throw new IOException("Invalid bundled asset path");
            }
            files.put(path, type);
        }
    }





    public WebResourceResponse open(String url) {
        String path = assetPathFromUrl(url, files.keySet());
        if (path == null) {
            return blocked();
        }
        String type = files.get(path);
        try {
            return new WebResourceResponse(type, "UTF-8", assets.open(path));
        } catch (IOException error) {
            return blocked();
        }
    }





    static String assetPathFromUrl(String url, Set<String> allowedFiles) {
        if (url == null || !url.startsWith(ROOT)) {
            return null;
        }
        try {
            URI resource = new URI(url.substring(ROOT.length()));
            if (
                resource.isAbsolute() ||
                resource.getRawQuery() != null ||
                resource.getRawFragment() != null
            ) {
                return null;
            }
            String path = resource.getPath();
            return allowedFiles.contains(path) ? path : null;
        } catch (URISyntaxException error) {
            return null;
        }
    }





    private WebResourceResponse blocked() {
        return new WebResourceResponse(
            "text/plain",
            "UTF-8",
            403,
            "Forbidden",
            new HashMap<>(),
            new ByteArrayInputStream(new byte[0])
        );
    }
}
