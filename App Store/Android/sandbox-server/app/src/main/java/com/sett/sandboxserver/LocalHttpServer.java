package com.sett.sandboxserver;

import java.io.*;
import java.util.*;
import java.util.concurrent.*;
import fi.iki.elonen.NanoHTTPD;

final class LocalHttpServer extends NanoHTTPD {
    static final int PORT = 8787;
    final PublicApi api;
    final RequestLog activity;
    final boolean direct;
    final String probeToken = UUID.randomUUID().toString();
    private final PayloadLimiter limiter = new PayloadLimiter();

    LocalHttpServer(Store store) { this(store, new RequestLog()); }

    LocalHttpServer(Store store, RequestLog activity) {
        this(store, activity, "127.0.0.1", false);
    }

    LocalHttpServer(Store store, RequestLog activity, String host, boolean direct) {
        super(host, PORT);
        if (host == null || host.trim().isEmpty() || "0.0.0.0".equals(host) || "::".equals(host))
            throw new IllegalArgumentException("A specific host is required");
        this.direct = direct;
        api = new PublicApi(store);
        this.activity = activity;
        setAsyncRunner(new LimitedRunner(activity));
    }

    @Override public Response serve(IHTTPSession session) {
        Map<String,String> headers = session.getHeaders();
        String length = headers.get("content-length");
        boolean body = headers.containsKey("transfer-encoding") ||
                (length != null && !length.trim().equals("0"));
        // Refuse protocol upgrades and never call parseBody().
        body |= headers.containsKey("upgrade") || headers.containsKey("expect");
        PublicApi.Reply reply = api.handle(session.getMethod().name(), session.getUri(),
                session.getQueryParameterString(), body);
        // Internal reachability probes count separately, never bypass the command filter.
        boolean healthCheck = !body && "GET".equals(session.getMethod().name())
                && "/status".equals(session.getUri()) && reply.code() == 200
                && probeToken.equals(headers.get("x-sandbox-health"));
        boolean fromTunnel = !direct && headers.containsKey("cf-connecting-ip") && headers.containsKey("cf-ray");
        activity.record(session.getMethod().name(), session.getUri(), reply.code(), fromTunnel, healthCheck, direct);
        Response.IStatus status = new Response.IStatus() {
            public int getRequestStatus() { return reply.code(); }
            public String getDescription() {
                return switch (reply.code()) {
                    case 200 -> "200 OK";
                    case 403 -> "403 Forbidden";
                    case 404 -> "404 Not Found";
                    case 429 -> "429 Too Many Requests";
                    default -> "500 Internal Server Error";
                };
            }
        };
        Response response = newFixedLengthResponse(status, reply.type(),
                limiter.stream(reply.body()), reply.body().length);
        response.addHeader("Connection", "close");
        response.addHeader("Cache-Control", "no-store, max-age=0");
        response.addHeader("X-Content-Type-Options", "nosniff");
        response.addHeader("X-Frame-Options", "DENY");
        response.addHeader("Referrer-Policy", "no-referrer");
        response.addHeader("Content-Security-Policy", "default-src 'none'; base-uri 'none'; frame-ancestors 'none'; form-action 'none'");
        if (reply.attachment() != null)
            response.addHeader("Content-Disposition", "attachment; filename=\"" + reply.attachment() + "\"");
        return response;
    }

    @Override protected boolean useGzipWhenAccepted(Response response) { return false; }

    static final class LimitedRunner implements AsyncRunner {
        private final Set<ClientHandler> clients = new HashSet<>();
        private final ExecutorService workers = Executors.newFixedThreadPool(10);
        private final RequestLog activity;
        private boolean stopped;
        LimitedRunner(RequestLog activity) { this.activity = activity; }

        public synchronized void exec(ClientHandler client) {
            if (stopped || clients.size() >= 10) { activity.refused(); client.close(); return; }
            clients.add(client);
            activity.connected();
            try { workers.execute(client); }
            catch (RejectedExecutionException e) { if (clients.remove(client)) activity.disconnected(); activity.refused(); client.close(); }
        }

        public synchronized void closed(ClientHandler client) { if (clients.remove(client)) activity.disconnected(); }

        public void closeAll() {
            List<ClientHandler> snapshot;
            synchronized (this) {
                stopped = true;
                snapshot = new ArrayList<>(clients);
                clients.clear();
                activity.allClosed();
            }
            for (ClientHandler client : snapshot) client.close();
            workers.shutdownNow();
        }
    }

    // Aggregate payload pacing, approximately 1 Mbps; HTTP/TLS/tunnel overhead is excluded.
    static final class PayloadLimiter {
        private long next;
        private synchronized long reserve(int bytes) {
            long start = Math.max(next, System.nanoTime());
            long end = start + bytes * 8_000L;
            next = end;
            return end;
        }
        InputStream stream(byte[] bytes) {
            return new InputStream() {
                private int position;
                public int read() throws IOException {
                    byte[] one = new byte[1];
                    return read(one, 0, 1) == -1 ? -1 : one[0] & 255;
                }
                public int read(byte[] buffer, int offset, int length) throws IOException {
                    if (length == 0) return 0;
                    if (position == bytes.length) return -1;
                    int count = Math.min(Math.min(length, 8192), bytes.length - position);
                    long end = reserve(count);
                    try {
                        long delay;
                        while ((delay = end - System.nanoTime()) > 0)
                            TimeUnit.NANOSECONDS.sleep(delay);
                    } catch (InterruptedException e) {
                        Thread.currentThread().interrupt(); throw new IOException("Stopped", e);
                    }
                    System.arraycopy(bytes, position, buffer, offset, count);
                    position += count;
                    return count;
                }
            };
        }
    }
}
