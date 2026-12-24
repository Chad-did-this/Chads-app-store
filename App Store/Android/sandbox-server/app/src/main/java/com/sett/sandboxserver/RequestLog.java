package com.sett.sandboxserver;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.List;

/** Bounded, on-device request history. Never stores IPs, query strings or content. */
final class RequestLog {
    static final int MAX_EVENTS = 100;
    record Event(long atMillis, String operation, String source, int status) {
        String outcome() {
            return switch (status) {
                case 200 -> "Allowed";
                case 403 -> "Blocked";
                case 404 -> "Not found";
                case 429 -> "Rate limited";
                default -> "Failed";
            };
        }
    }
    record Snapshot(long requests, long allowed, long rejected, long checks,
                    long connections, long refusedSockets, int activeSockets,
                    long revision, List<Event> events) {
        Event latest() { return events.isEmpty() ? null : events.get(0); }
    }
    private final ArrayDeque<Event> events = new ArrayDeque<>();
    private long requests, allowed, rejected, checks, connections, refusedSockets, revision;
    private int activeSockets;

    synchronized void connected() { connections++; activeSockets++; }
    synchronized void disconnected() { if (activeSockets > 0) activeSockets--; }
    synchronized void refused() { refusedSockets++; }
    synchronized void allClosed() { activeSockets = 0; }

    synchronized void record(String method, String path, int status, boolean fromTunnel, boolean healthCheck) {
        record(method, path, status, fromTunnel, healthCheck, false);
    }

    synchronized void record(String method, String path, int status, boolean fromTunnel, boolean healthCheck, boolean direct) {
        if (healthCheck) { checks++; return; }
        requests++;
        if (status == 200) allowed++;
        else rejected++;
        String operation = "Unlisted request";
        if ("GET".equals(method)) {
            if ("/status".equals(path)) operation = "Check server";
            else if ("/".equals(path) || "/files".equals(path)) operation = "View file list";
            else if ("/read".equals(path)) operation = "Read file";
            else if ("/download".equals(path)) operation = "Download file";
        } else operation = "Unsupported method";
        events.addFirst(new Event(System.currentTimeMillis(), operation,
                direct ? "Direct" : fromTunnel ? "Tunnel" : "Local / unknown", status));
        while (events.size() > MAX_EVENTS) events.removeLast();
        revision++;
    }

    synchronized Snapshot snapshot() {
        return new Snapshot(requests, allowed, rejected, checks, connections, refusedSockets,
                activeSockets, revision, new ArrayList<>(events));
    }
}
