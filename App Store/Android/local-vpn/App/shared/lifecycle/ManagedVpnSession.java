package com.chads.localvpn.vpn.lifecycle;

public interface ManagedVpnSession extends AutoCloseable {

    void startSessionEngine() throws Exception;
    boolean isSessionEngineHealthy();
    void updateSessionTrafficStatistics();

    default void cancelSessionNetworkOperations() throws Exception {}

    default String getSessionDisplayName() {

        return "VPN";
    }
    void close() throws Exception;

    interface Factory {
        ManagedVpnSession createSession(VpnSessionCancellationToken sessionCancellationToken) throws Exception;
    }
}
