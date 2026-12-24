package com.sett.sandboxserver;

import java.util.Locale;
import java.net.*;
import javax.net.ssl.SSLException;

/** Converts client output into safe, actionable labels; never exposes raw logs or credentials. */
final class TunnelDiagnostics {
    static String issue(String line) {
        String lower=line.toLowerCase(Locale.ROOT);
        if (lower.contains("flag provided but not defined") || lower.contains("unknown flag") || lower.contains("incorrect usage")) return "Cloudflare client rejected its startup options.";
        if (lower.contains("x509:") || lower.contains("certificate signed by unknown authority") || lower.contains("certificate verify failed")) return "Cloudflare TLS certificate verification failed. Check device date/time.";
        if (lower.contains("status 429") || lower.contains("too many requests")) return "Cloudflare temporarily rate limited the connection.";
        if (lower.contains("failed to request quick tunnel") || lower.contains("failed to unmarshal quick tunnel")) {
            if (lower.contains("lookup") || lower.contains("no such host")) return "Could not resolve the Cloudflare service.";
            if (lower.contains("deadline") || lower.contains("timeout")) return "The Cloudflare address request timed out.";
            return "Cloudflare could not assign a public address.";
        }
        if (lower.contains("could not lookup srv") || lower.contains("error looking up cloudflare edge") || lower.contains("dns query failed") || lower.contains("couldn't resolve srv") || lower.contains("no such host")) return "Cloudflare DNS discovery failed on this network.";
        if (lower.contains("failed to dial") || lower.contains("unable to establish connection") || lower.contains("connection refused") || lower.contains("no route to host") || lower.contains("failed to serve tunnel connection") || lower.contains("quic handshake") || lower.contains("network is unreachable")) return "Could not reach the Cloudflare tunnel endpoint. The network may block outbound port 7844.";
        if (lower.contains("permission denied") && (lower.contains("exec") || lower.contains("binary"))) return "Android denied execution of the bundled Cloudflare client.";
        if (lower.contains("connection timed out") || lower.contains("i/o timeout")) return "Connection timed out while reaching Cloudflare.";
        return "";
    }

    static String checkStatus(int code, boolean expectedBody) {
        if (code==200) return expectedBody ? "" : "Public link responded, but not with this server's status.";
        if (code==502 || code==503 || code==504 || code==530 || code==521 || code==522) return "Cloudflare has not reached the local server yet (HTTP "+code+").";
        if (code==429) return "Public status check was rate limited (HTTP 429).";
        return "Public link returned HTTP "+code+" rather than the expected status.";
    }

    static String checkException(Exception e) {
        if (e instanceof UnknownHostException) return "The public address has not resolved on this phone yet.";
        if (e instanceof SSLException) return "Public HTTPS certificate check failed. Check network and device time.";
        if (e instanceof SocketTimeoutException) return "Public HTTPS check timed out.";
        if (e instanceof ConnectException) return "Could not connect to the public HTTPS address.";
        return "Public HTTPS check failed.";
    }
}
