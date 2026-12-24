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
    private static final long STARTUP_TIMEOUT_MS = 120000;
    private volatile String status = "Public access off";
    private volatile String verifiedUrl = "", assignedUrl = "";
    private Process process;
    private long generation;
    private boolean everVerified;
    private String lastProblem = "";
    private long lastEdgeProblemAt = 0;

    String status() { return status; }
    String verifiedUrl() { return verifiedUrl; }
    String assignedUrl() { return assignedUrl; }
    synchronized boolean isRunning() { return process != null && process.isAlive(); }

    synchronized void start(Context context, String probeToken) {
        if (process != null && process.isAlive()) return;
        final long ticket = ++generation;
        verifiedUrl = ""; assignedUrl = ""; lastProblem = ""; lastEdgeProblemAt=0; everVerified = false;
        status = "Requesting a public address from Cloudflare…";
        File binary = new File(context.getApplicationInfo().nativeLibraryDir, "libcloudflared.so");
        if (!binary.isFile() || !binary.canExecute()) {
            status = "Cloudflare client not installed or executable on this device.";
            return;
        }
        File home = new File(context.getFilesDir(), "tunnel-runtime");
        if (!home.isDirectory() && !home.mkdirs()) {
            status = "Cannot create private tunnel directory.";
            return;
        }
        try {
            ProcessBuilder builder = new ProcessBuilder(binary.getAbsolutePath(), "tunnel",
                    "--no-autoupdate", "--protocol", "auto", "--metrics", "127.0.0.1:0",
                    "--url", "http://127.0.0.1:" + LocalHttpServer.PORT);
            builder.directory(home);
            builder.redirectErrorStream(true);
            Map<String,String> env = builder.environment();
            env.clear();
            env.put("HOME", home.getAbsolutePath());
            env.put("TMPDIR", context.getCacheDir().getAbsolutePath());
            env.put("PATH", "/system/bin");
            // Use only Android's system trust stores (including Android 14+ Conscrypt).
            env.put("SSL_CERT_DIR", "/apex/com.android.conscrypt/cacerts:/system/etc/security/cacerts");
            process = builder.start();
            final Process launched = process;
            Thread reader = new Thread(() -> drain(launched, ticket, probeToken), "tunnel-output");
            reader.setDaemon(true); reader.start();
            Thread watchdog = new Thread(() -> watchStartup(ticket), "tunnel-timeout");
            watchdog.setDaemon(true); watchdog.start();
        } catch (Exception ex) {
            process = null;
            status = "Cloudflare client could not launch (" + ex.getClass().getSimpleName() + ").";
        }
    }

    private void drain(Process launched, long ticket, String probeToken) {
        boolean startedProbe = false;
        int exitCode = -1;
        try (BufferedReader lines = new BufferedReader(new InputStreamReader(
                launched.getInputStream(), StandardCharsets.UTF_8))) {
            String line;
            while ((line = lines.readLine()) != null) {
                if (!startedProbe) {
                    Matcher match = QUICK_URL.matcher(line);
                    if (match.find()) {
                        startedProbe = true;
                        final String assigned = match.group();
                        synchronized (this) {
                            if (ticket == generation) {
                                assignedUrl = assigned;
                                status = "Public address assigned; checking HTTPS…";
                            }
                        }
                        Thread probe = new Thread(() -> verify(assigned, ticket, probeToken), "tunnel-verify");
                        probe.setDaemon(true); probe.start();
                    }
                }
                String issue = TunnelDiagnostics.issue(line);
                if (!issue.isEmpty()) noteProblem(ticket, issue);
                else if (line.contains("Registered tunnel connection")) {
                    synchronized (this) {
                        if (ticket == generation && verifiedUrl.isEmpty()) {
                            lastProblem="";lastEdgeProblemAt=0;
                            status = "Cloudflare connected; verifying public HTTPS…";
                        }
                    }
                }
            }
            exitCode = launched.waitFor();
        } catch (Exception ex) {
            launched.destroyForcibly();
        } finally {
            synchronized (this) {
                if (ticket == generation) {
                    process = null; verifiedUrl = ""; assignedUrl = "";
                    status = lastProblem.isEmpty() ? "Cloudflare exited (code " + exitCode + "). Start public to retry."
                            : lastProblem + " Cloudflare stopped. Start public to retry.";
                    generation++;
                }
            }
        }
    }

    private void watchStartup(long ticket) {
        try { Thread.sleep(STARTUP_TIMEOUT_MS); }
        catch(InterruptedException ex) { Thread.currentThread().interrupt(); return; }
        synchronized(this) {
            if(ticket != generation || process==null || everVerified) return;
            String reason = lastProblem.isEmpty() ? (assignedUrl.isEmpty()
                    ? "Cloudflare did not assign an address." : "The address was assigned but HTTPS did not verify.")
                    : lastProblem;
            Process old=process;
            generation++; process=null; verifiedUrl=""; assignedUrl="";
            status="Timed out after 2 minutes. "+reason+" Local server is still running; retry public access.";
            old.destroyForcibly();
        }
    }

    private void verify(String assigned, long ticket, String probeToken) {
        // Never follow redirects or change the allowlist based on the public response.
        while (active(ticket)) {
            boolean ready = false;
            String failure="";
            HttpsURLConnection connection = null;
            try {
                connection = (HttpsURLConnection) new URL(assigned + "/status").openConnection();
                connection.setInstanceFollowRedirects(false);
                connection.setUseCaches(false);
                connection.setRequestProperty("Cache-Control", "no-cache");
                connection.setRequestProperty("X-Sandbox-Health", probeToken);
                connection.setConnectTimeout(7000);
                connection.setReadTimeout(7000);
                int code = connection.getResponseCode();
                if (code == 200) {
                    try (var input = connection.getInputStream()) {
                        byte[] bytes = new byte[49];
                        int offset = 0;
                        while (offset < bytes.length) {
                            int read = input.read(bytes, offset, bytes.length - offset);
                            if (read < 0) break;
                            offset += read;
                        }
                        ready = "{\"status\":\"online\"}".equals(new String(bytes, 0, offset, StandardCharsets.UTF_8));
                    }
                }
                failure = TunnelDiagnostics.checkStatus(code,ready);
            } catch (Exception ex) { failure=TunnelDiagnostics.checkException(ex); }
            finally { if (connection != null) connection.disconnect(); }
            synchronized(this) {
                if(ticket!=generation || process==null) return;
                if (ready) {
                    everVerified = true;
                    verifiedUrl = assigned;
                    lastProblem = "";lastEdgeProblemAt=0;
                    status = "Public server online — verified HTTPS";
                } else {
                    verifiedUrl = "";
                    // Preserve a more specific edge/DNS diagnosis from cloudflared when available.
                    if(lastProblem.isEmpty() || lastEdgeProblemAt==0 || System.nanoTime()-lastEdgeProblemAt>15_000_000_000L) lastProblem=failure;
                    status = "Checking public HTTPS. " + (lastProblem.isEmpty()?failure:lastProblem);
                }
            }
            try { Thread.sleep(ready ? 30_000 : 6000); }
            catch (InterruptedException e) { Thread.currentThread().interrupt(); return; }
        }
    }

    private synchronized boolean active(long ticket) {
        return generation == ticket && process != null && process.isAlive();
    }

    private synchronized void noteProblem(long ticket, String issue) {
        if(ticket!=generation || process==null || !verifiedUrl.isEmpty()) return;
        lastProblem=issue;lastEdgeProblemAt=System.nanoTime();
        status="Connecting: "+issue;
    }

    synchronized void stop() {
        generation++;
        Process old = process;
        process = null;
        status = "Public access off";
        verifiedUrl = ""; assignedUrl = ""; lastProblem = ""; lastEdgeProblemAt=0; everVerified=false;
        if (old != null) old.destroyForcibly();
    }
}
