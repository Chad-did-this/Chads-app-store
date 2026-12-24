package com.sett.sandboxserver;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.*;
import java.util.function.LongSupplier;

/** The only entry point for requests originating from the public internet. */
final class PublicApi {
    record Reply(int code, String type, byte[] body, String attachment) {}
    private final Store store;
    private final LongSupplier clock;
    private long windowStart;
    private int count;
    private long allowed, denied;

    PublicApi(Store store) { this(store, System::nanoTime); }
    PublicApi(Store store, LongSupplier clock) {
        this.store = store; this.clock = clock; windowStart = clock.getAsLong();
    }

    synchronized long allowed() { return allowed; }
    synchronized long denied() { return denied; }

    private synchronized boolean quota() {
        long now = clock.getAsLong();
        if (now - windowStart >= 60_000_000_000L) { windowStart = now; count = 0; }
        return ++count <= 60;
    }

    private synchronized Reply track(Reply response) {
        if (response.code() == 200) allowed++; else denied++;
        return response;
    }

    private static Reply plain(int code, String message) {
        return new Reply(code, "text/plain; charset=utf-8", message.getBytes(StandardCharsets.UTF_8), null);
    }

    Reply handle(String method, String path, String rawQuery, boolean bodyPresent) {
        // Never dispatch a request to a shell, OS command, owner control or storage writer.
        if (!quota()) return track(plain(429, "Rate limit exceeded"));
        if (!"GET".equals(method) || bodyPresent) return track(plain(403, "Request denied"));
        if (path == null) return track(plain(403, "Request denied"));
        String query = rawQuery == null ? "" : rawQuery;
        try {
            switch (path) {
                case "/status":
                    if (!query.isEmpty()) break;
                    return track(new Reply(200, "application/json; charset=utf-8",
                            "{\"status\":\"online\"}".getBytes(StandardCharsets.UTF_8), null));
                case "/":
                case "/files":
                    if (!query.isEmpty()) break;
                    return track(listPage());
                case "/read":
                case "/download":
                    if (!query.startsWith("name=")) break;
                    String name = query.substring(5);
                    if (!Store.validName(name)) break;
                    byte[] data = store.publicFile(name);
                    boolean download = path.equals("/download");
                    return track(new Reply(200, download ? "application/octet-stream" : "text/plain; charset=utf-8",
                            data, download ? name : null));
                default: break;
            }
        } catch (IOException e) {
            return track(plain(404, "File not found"));
        }
        return track(plain(403, "Request denied"));
    }

    private Reply listPage() throws IOException {
        StringBuilder html = new StringBuilder("<!doctype html><html lang=en><meta charset=utf-8>"
                + "<meta name=viewport content=\"width=device-width,initial-scale=1\">"
                + "<title>Public files</title><h1>Public files</h1><ul>");
        List<String> names = store.publicNames();
        // Names are restricted to ASCII letters, digits, dots, hyphens and underscores.
        for (String n : names) html.append("<li>").append(n).append(" — <a href=\"/read?name=")
                .append(n).append("\">Read</a> · <a href=\"/download?name=").append(n)
                .append("\">Download</a></li>");
        html.append("</ul>");
        if (names.isEmpty()) html.append("<p>No published files.</p>");
        html.append("</html>");
        return new Reply(200, "text/html; charset=utf-8",
                html.toString().getBytes(StandardCharsets.UTF_8), null);
    }
}
