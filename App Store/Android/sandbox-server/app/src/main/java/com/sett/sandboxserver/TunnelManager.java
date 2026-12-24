package com.sett.sandboxserver;

import android.content.Context;
import java.io.BufferedReader;
import java.io.File;
import java.io.InputStreamReader;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import javax.net.ssl.HttpsURLConnection;

/** Owns the bundled Cloudflare process. All arguments are fixed by app code. */
final class TunnelManager {
    private static final Pattern QUICK_URL = Pattern.compile("https://[a-z0-9-]{1,63}\\.trycloudflare\\.com(?=[\\s|\"]|$)");
    private volatile String status = "Public access off";
    private volatile String verifiedUrl = "";
    private Process process;
    private long generation;

    String status() { return status; }
    String verifiedUrl() { return verifiedUrl; }
    synchronized boolean isRunning() { return process != null && process.isAlive(); }

    synchronized void start(Context context, String probeToken) {
        if (process != null && process.isAlive()) return;
        final long ticket = ++generation;
        verifiedUrl = "";
        status = "Starting public tunnel…";
        File binary = new File(context.getApplicationInfo().nativeLibraryDir, "libcloudflared.so");
        if (!binary.isFile() || !binary.canExecute()) {
            status = "Cloudflare client not installed for this device";
            return;
        }
        File home = new File(context.getFilesDir(), "tunnel-runtime");
        if (!home.isDirectory() && !home.mkdirs()) {
            status = "Cannot create private tunnel directory";
            return;
        }
        try {
            ProcessBuilder builder = new ProcessBuilder(binary.getAbsolutePath(), "tunnel",
                    "--no-autoupdate", "--protocol", "http2", "--metrics", "127.0.0.1:0",
                    "--url", "http://127.0.0.1:" + LocalHttpServer.PORT);
            builder.directory(home);
            builder.redirectErrorStream(true);
            Map<String,String> env = builder.environment();
            env.clear();
            env.put("HOME", home.getAbsolutePath());
            env.put("TMPDIR", context.getCacheDir().getAbsolutePath());
            env.put("PATH", "/system/bin");
            env.put("SSL_CERT_DIR", "/system/etc/security/cacerts");
            process = builder.start();
            final Process launched = process;
            Thread reader = new Thread(() -> drain(launched, ticket, probeToken), "tunnel-output");
            reader.setDaemon(true);
            reader.start();
        } catch (Exception ex) {
            process = null;
            status = "Cloudflare launch failed: " + ex.getClass().getSimpleName();
        }
    }

    private void drain(Process launched, long ticket, String probeToken) {
        boolean startedProbe = false;
        try (BufferedReader lines = new BufferedReader(new InputStreamReader(
                launched.getInputStream(), StandardCharsets.UTF_8))) {
            String line;
            while ((line = lines.readLine()) != null) {
                if (!startedProbe) {
                    Matcher match = QUICK_URL.matcher(line);
                    if (match.find()) {
                        startedProbe = true;
                        final String assigned = match.group();
                        update(ticket, "URL assigned; checking public reachability…", "");
                        Thread probe = new Thread(() -> verify(assigned, ticket, probeToken), "tunnel-verify");
                        probe.setDaemon(true);
                        probe.start();
                    }
                }
            }
            launched.waitFor();
        } catch (Exception ex) {
            launched.destroyForcibly();
        } finally {
            synchronized (this) {
                if (ticket == generation) {
                    process = null;
                    verifiedUrl = "";
                    status = "Cloudflare disconnected. Tap Start public to retry.";
                    generation++;
                }
            }
        }
    }

    private void verify(String assigned, long ticket, String probeToken) {
        // HTTPS verification is deliberately restricted to the generated Quick Tunnel host.
        // No redirects, no untrusted shell arguments and no request to arbitrary origin.
        boolean wasOnline = false;
        while (active(ticket)) {
            boolean ready = false;
            HttpsURLConnection connection = null;
            try {
                connection = (HttpsURLConnection) new URL(assigned + "/status").openConnection();
                connection.setInstanceFollowRedirects(false);
                connection.setRequestProperty("X-Sandbox-Health", probeToken);
                connection.setConnectTimeout(7000);
                connection.setReadTimeout(7000);
                if (connection.getResponseCode() == 200) {
                    try (var input = connection.getInputStream()) {
                        byte[] bytes = new byte[49];
                        int offset = 0;
                        while (offset < bytes.length) {
                            int read = input.read(bytes, offset, bytes.length - offset);
                            if (read < 0) break;
                            offset += read;
                        }
                        ready = "{\"status\":\"online\"}".equals(
                                new String(bytes, 0, offset, StandardCharsets.UTF_8));
                    }
                }
            } catch (Exception ignored) { }
            finally { if (connection != null) connection.disconnect(); }
            if (ready) {
                update(ticket, "Public server online — verified HTTPS", assigned);
                wasOnline = true;
            } else if (wasOnline) {
                update(ticket, "Public link not responding; checking…", "");
                wasOnline = false;
            }
            try { Thread.sleep(ready ? 30_000 : 6000); }
            catch (InterruptedException e) { Thread.currentThread().interrupt(); return; }
        }
    }

    private synchronized boolean active(long ticket) {
        return generation == ticket && process != null && process.isAlive();
    }

    private synchronized void update(long ticket, String text, String url) {
        if (ticket == generation && process != null) { status = text; verifiedUrl = url; }
    }

    synchronized void stop() {
        generation++;
        Process old = process;
        process = null;
        status = "Public access off";
        verifiedUrl = "";
        if (old != null) old.destroyForcibly();
    }
}
