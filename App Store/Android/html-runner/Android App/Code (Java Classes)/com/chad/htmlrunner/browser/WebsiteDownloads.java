package com.chad.htmlrunner.browser;

import android.app.Activity;
import android.content.Intent;
import android.net.Uri;
import android.os.Handler;
import android.os.Looper;
import android.util.Base64;
import android.webkit.URLUtil;
import android.webkit.WebView;
import android.widget.Toast;
import org.json.JSONTokener;
import org.json.JSONObject;
import java.io.OutputStream;
import java.util.UUID;

public final class WebsiteDownloads {
    public static final int SAVE = 42;
    private static final int LIMIT = 20 * 1024 * 1024;
    private final Activity activity;
    private final WebView web;
    private final LocalHttpsOrigin origin;
    private final Handler handler = new Handler(Looper.getMainLooper());
    private byte[] pending;
    private boolean busy;
    private boolean closed;

    public WebsiteDownloads(Activity activity, WebView web, LocalHttpsOrigin origin) {
        this.activity = activity;
        this.web = web;
        this.origin = origin;
    }





    public void download(String url, String agent, String disposition, String mime, long length) {
        if (closed || busy || web.getUrl() == null || !origin.owns(Uri.parse(web.getUrl()))) return;
        String name = URLUtil.guessFileName(url.startsWith("data:") || url.startsWith("blob:") ? "download" : url, disposition, mime);
        if (name.length() > 120) name = name.substring(0, 120);
        if (url.startsWith("data:")) {
            saveData(url, name);
        } else if (url.startsWith("blob:") || origin.owns(Uri.parse(url))) {
            busy = true;
            String key = "__htmlRunner_" + UUID.randomUUID().toString().replace("-", "");
            String script = "(async()=>{try{let r=await fetch(" + JSONObject.quote(url) + ");if(!r.ok)throw Error();"
                + "let b=await r.blob();if(b.size>" + LIMIT + ")throw Error();let f=new FileReader();"
                + "f.onload=()=>window['"+key+"']=f.result;f.onerror=()=>window['"+key+"']='ERROR';f.readAsDataURL(b);"
                + "}catch(e){window['"+key+"']='ERROR'}})()";
            web.evaluateJavascript(script, null);
            poll(key, name, 0);
        } else if ("https".equals(Uri.parse(url).getScheme())) {
            try { activity.startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse(url))); }
            catch (Exception e) { notifyUser("No external browser available"); }
        } else notifyUser("Unsupported download address");
    }





    private void poll(String key, String name, int attempt) {
        if (closed) return;
        if (attempt >= 100 || web.getUrl() == null || !origin.owns(Uri.parse(web.getUrl()))) {
            busy = false; notifyUser("Download timed out"); return;
        }
        web.evaluateJavascript("window['"+key+"'] || null", result -> {
            if (closed) return;
            try {
                Object value = new JSONTokener(result).nextValue();
                if (value instanceof String) {
                    web.evaluateJavascript("delete window['"+key+"']", null);
                    busy = false;
                    if ("ERROR".equals(value)) notifyUser("Could not read download or file is too large");
                    else saveData((String)value, name);
                    return;
                }
            } catch (Exception ignored) { }
            handler.postDelayed(() -> poll(key, name, attempt + 1), 200);
        });
    }





    private void saveData(String data, String name) {
        try {
            int comma = data.indexOf(',');
            if (!data.startsWith("data:") || comma < 0 || data.length() > LIMIT * 2L) throw new Exception();
            String header = data.substring(5, comma);
            String mime = header.split(";", 2)[0];
            if (mime.isEmpty()) mime = "application/octet-stream";
            byte[] bytes = header.endsWith(";base64")
                ? Base64.decode(data.substring(comma + 1), Base64.DEFAULT)
                : Uri.decode(data.substring(comma + 1)).getBytes(java.nio.charset.StandardCharsets.UTF_8);
            if (bytes.length > LIMIT) throw new Exception();
            pending = bytes;
            busy = true;
            Intent intent = new Intent(Intent.ACTION_CREATE_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE)
                .setType(mime).putExtra(Intent.EXTRA_TITLE, name);
            activity.startActivityForResult(intent, SAVE);
        } catch (Exception e) { pending = null; busy = false; notifyUser("Download could not be saved (20 MB limit)"); }
    }





    public void result(int resultCode, Intent data) {
        byte[] bytes = pending;
        pending = null;
        busy = false;
        if (closed || resultCode != Activity.RESULT_OK || data == null || data.getData() == null || bytes == null) return;
        try (OutputStream output = activity.getContentResolver().openOutputStream(data.getData(), "wt")) {
            if (output == null) throw new Exception();
            output.write(bytes);
            notifyUser("File saved");
        } catch (Exception e) { notifyUser("Could not write file"); }
    }

    public void close() {
        closed = true;
        pending = null;
        handler.removeCallbacksAndMessages(null);
    }

    private void notifyUser(String message) {
        Toast.makeText(activity, message, Toast.LENGTH_LONG).show();
    }
}
