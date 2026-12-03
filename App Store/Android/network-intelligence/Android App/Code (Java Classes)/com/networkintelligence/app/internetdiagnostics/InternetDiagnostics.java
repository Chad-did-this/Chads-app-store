package com.networkintelligence.app.internetdiagnostics;

import com.networkintelligence.app.networkconnection.NetworkConnection;
import com.networkintelligence.app.backgroundtasks.CancellationToken;

import org.json.JSONException;
import org.json.JSONObject;

import java.io.IOException;
import java.io.InputStream;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.util.Locale;
import javax.net.ssl.HttpsURLConnection;

public final class InternetDiagnostics {
    private static final int CONNECTION_TIMEOUT_MS = 5000;
    private static final int READ_TIMEOUT_MS = 5000;
    private static final int IP_RESPONSE_LIMIT_BYTES = 16384;
    private static final int DOWNLOAD_SIZE_BYTES = 1_000_000;
    private static final long REQUEST_LIMIT_NANOS = 15_000_000_000L;


    private InternetDiagnostics() {
    }


    public static String inspect(NetworkConnection network, CancellationToken cancellation)
        throws IOException {
        network.requireCurrent(cancellation);
        String operatorResult;

        try {
            operatorResult = lookupOperator(network, cancellation);
        } catch (IOException | JSONException unavailable) {
            network.requireCurrent(cancellation);
            operatorResult = "Public IP / operator unavailable";
        }

        String downloadResult;

        try {
            downloadResult = measureDownload(network, cancellation);
        } catch (IOException unavailable) {
            network.requireCurrent(cancellation);
            downloadResult = "Download / latency test unavailable";
        }

        network.requireCurrent(cancellation);
        return operatorResult + "\n\n" + downloadResult;
    }


    private static String lookupOperator(NetworkConnection network, CancellationToken cancellation)
        throws IOException, JSONException {
        long deadline = System.nanoTime() + REQUEST_LIMIT_NANOS;
        HttpsURLConnection connection = connect(network, cancellation, "https://ipinfo.io/json");

        try (CancellationToken.Registration registration = cancellation.register(connection::disconnect)) {
            network.requireCurrent(cancellation);
            requireSuccess(connection);

            try (InputStream stream = connection.getInputStream()) {
                byte[] body = ResponseReader.readLimited(
                    stream, IP_RESPONSE_LIMIT_BYTES, deadline, cancellation,
                    () -> network.requireCurrent(cancellation)
                );
                JSONObject response = new JSONObject(new String(body, StandardCharsets.UTF_8));

                return "Public IP: " + response.optString("ip", "Unavailable")
                    + "\nNetwork operator: " + response.optString("org", "Unavailable");
            }
        } finally {
            connection.disconnect();
        }
    }


    private static String measureDownload(NetworkConnection network, CancellationToken cancellation)
        throws IOException {
        HttpsURLConnection connection = connect(
            network, cancellation, "https://speed.cloudflare.com/__down?bytes=" + DOWNLOAD_SIZE_BYTES
        );

        try (CancellationToken.Registration registration = cancellation.register(connection::disconnect)) {
            network.requireCurrent(cancellation);
            long startedNanos = System.nanoTime();
            requireSuccess(connection);
            long responseNanos = System.nanoTime();
            int downloadedBytes;

            try (InputStream stream = connection.getInputStream()) {
                downloadedBytes = ResponseReader.readExactly(
                    stream, DOWNLOAD_SIZE_BYTES, startedNanos + REQUEST_LIMIT_NANOS,
                    cancellation, () -> network.requireCurrent(cancellation)
                );
            }

            double elapsedSeconds = (System.nanoTime() - startedNanos) / 1_000_000_000.0;
            double responseMilliseconds = (responseNanos - startedNanos) / 1_000_000.0;
            double megabitsPerSecond = downloadedBytes * 8.0 / elapsedSeconds / 1_000_000.0;

            return String.format(
                Locale.US,
                "HTTPS response latency: %.0f ms\nShort download estimate: %.2f Mbps (%d bytes)",
                responseMilliseconds, megabitsPerSecond, downloadedBytes
            );
        } finally {
            connection.disconnect();
        }
    }


    private static HttpsURLConnection connect(
        NetworkConnection network,
        CancellationToken cancellation,
        String address
    ) throws IOException {
        network.requireCurrent(cancellation);
        HttpsURLConnection connection = network.openHttpsConnection(new URL(address));
        connection.setConnectTimeout(CONNECTION_TIMEOUT_MS);
        connection.setReadTimeout(READ_TIMEOUT_MS);
        connection.setInstanceFollowRedirects(false);
        connection.setUseCaches(false);
        connection.setRequestProperty("Accept-Encoding", "identity");
        return connection;
    }


    private static void requireSuccess(HttpsURLConnection connection) throws IOException {
        if (connection.getResponseCode() != HttpsURLConnection.HTTP_OK) {
            throw new IOException("The diagnostic service returned an unsuccessful response.");
        }
    }
}
