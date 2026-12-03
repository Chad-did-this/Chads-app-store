package com.networkintelligence.app.internet.diagnostics;

import java.io.*;
import com.networkintelligence.app.networkconfiguration.connection.WifiSnapshot;
import java.net.*;
import java.nio.charset.StandardCharsets;
import javax.net.ssl.HttpsURLConnection;
import org.json.JSONObject;

public final class InternetDiagnostics {
    private static HttpsURLConnection connect(WifiSnapshot wifi, String url) throws IOException {
        if (!wifi.current()) throw new IOException("Wi-Fi changed");
        HttpsURLConnection connection = (HttpsURLConnection) wifi.network.openConnection(new URL(url));
        connection.setConnectTimeout(5000);
        connection.setReadTimeout(5000);
        connection.setInstanceFollowRedirects(false);
        connection.setUseCaches(false);
        return connection;
    }


    public static String inspect(WifiSnapshot wifi) throws Exception {
        StringBuilder result = new StringBuilder();
        HttpsURLConnection ip = connect(wifi, "https://ipinfo.io/json");
        try {
            if (ip.getResponseCode() != 200) throw new IOException("IP lookup unavailable");
            ByteArrayOutputStream data = new ByteArrayOutputStream();
            try (InputStream stream = ip.getInputStream()) {
                byte[] buffer = new byte[1024]; int n;
                while ((n = stream.read(buffer)) != -1) {
                    if (data.size() + n > 16384 || !wifi.current()) throw new IOException("Response limit or network change");
                    data.write(buffer, 0, n);
                }
            }
            JSONObject json = new JSONObject(new String(data.toByteArray(), StandardCharsets.UTF_8));
            result.append("Public IP: ").append(json.optString("ip", "Unavailable")).append("\nNetwork operator: ").append(json.optString("org", "Unavailable")).append("\n");
        } catch (Exception e) { result.append("Public IP / operator unavailable\n"); } finally { ip.disconnect(); }
        HttpsURLConnection speed = connect(wifi, "https://speed.cloudflare.com/__down?bytes=1000000");
        try {
            long start = System.nanoTime();
            if (speed.getResponseCode() != 200) throw new IOException("Test unavailable");
            long first = System.nanoTime();
            int total = 0;
            try (InputStream stream = speed.getInputStream()) {
                byte[] buffer = new byte[8192]; int n;
                while ((n = stream.read(buffer)) != -1) {
                    total += n;
                    if (total > 1000000 || !wifi.current() || System.nanoTime() - start > 15_000_000_000L) throw new IOException("Test limit reached");
                }
            }
            double elapsed = (System.nanoTime() - start) / 1e9;
            result.append(String.format(java.util.Locale.US, "HTTPS response latency: %.0f ms\nShort download estimate: %.2f Mbps (%d bytes)", (first-start)/1e6, total*8.0/elapsed/1e6, total));
        } catch (Exception e) { result.append("Download / latency test unavailable"); } finally { speed.disconnect(); }
        return result.toString();
    }
}
