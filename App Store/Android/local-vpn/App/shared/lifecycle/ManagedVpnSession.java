package com.chads.localvpn.vpn.lifecycle;

public interface ManagedVpnSession extends AutoCloseable {
    void start() throws Exception;
    boolean healthy();
    void updateSessionTrafficStatistics();
    default String label() { return "VPN"; }
    void close() throws Exception;

    interface Factory {
        ManagedVpnSession create(VpnSessionCancellationToken token) throws Exception;
    }
}
