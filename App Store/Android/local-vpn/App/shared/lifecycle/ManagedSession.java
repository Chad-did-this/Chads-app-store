package com.chads.localvpn.vpn.lifecycle;

public interface ManagedSession extends AutoCloseable {
    void start() throws Exception;
    boolean healthy();
    void sample();
    default String label() { return "VPN"; }
    void close() throws Exception;

    interface Factory {
        ManagedSession create(SessionToken token) throws Exception;
    }
}
