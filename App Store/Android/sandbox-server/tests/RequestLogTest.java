package com.sett.sandboxserver;

final class RequestLogTest {
    private static void check(boolean condition, String name) {
        if (!condition) throw new AssertionError(name);
        System.out.println("PASS " + name);
    }

    public static void main(String[] args) {
        RequestLog log = new RequestLog();
        log.connected();
        log.record("GET", "/status", 200, true, true);
        check(log.snapshot().requests()==0 && log.snapshot().checks()==1, "internal health check separated from visitors");
        log.record("GET", "/download", 200, true, false);
        log.record("GET", "/shutdown\nspoofed-log", 403, true, false);
        log.record("POST", "/read", 403, false, false);
        RequestLog.Snapshot s = log.snapshot();
        check(s.requests()==3 && s.allowed()==1 && s.rejected()==2, "allowed and rejected count accurately");
        check(s.events().get(0).operation().equals("Unsupported method"), "newest event first");
        check(s.events().get(1).operation().equals("Unlisted request") && !s.events().get(1).operation().contains("spoof"), "untrusted request text not stored");
        check(s.events().get(2).source().equals("Tunnel"), "tunnel source label recorded");
        log.disconnected();log.refused();
        check(log.snapshot().activeSockets()==0 && log.snapshot().connections()==1 && log.snapshot().refusedSockets()==1, "connection counts tracked");
        for(int i=0;i<150;i++)log.record("GET","/files",200,false,false);
        check(log.snapshot().events().size()==RequestLog.MAX_EVENTS && log.snapshot().requests()==153,"history bounded without losing totals");
        log.connected();log.allClosed();check(log.snapshot().activeSockets()==0,"stopping clears active connections");
        System.out.println("8 activity checks passed.");
    }
}
