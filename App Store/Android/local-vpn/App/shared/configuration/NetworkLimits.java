package com.chads.localvpn.data;

public final class NetworkLimits {

    public static final int RESOURCE_RELEASE_WORKERS = 4;
    public static final int RESOURCE_RELEASE_QUEUE_CAPACITY = 128;
    public static final long NATIVE_TERMINATION_WAIT_MILLISECONDS = 2000;
    public static final long LIFECYCLE_OPERATION_TIMEOUT_MS = 10_000;

    private NetworkLimits() {}

    public static final int SOCKS_SESSION_LIMIT = 16;
    public static final int SOCKS_RELAY_WORKERS = 32;
    public static final int SOCKS_PENDING_CONNECTION_LIMIT = 16;
    public static final int SOCKS_LISTENER_BACKLOG = 32;
    public static final int HANDSHAKE_READ_TIMEOUT_MS = 10_000;
    public static final int TCP_CONNECT_TIMEOUT_MS = 10_000;
    public static final int TCP_IDLE_TIMEOUT_MS = 120_000;
    public static final int DNS_TCP_IDLE_TIMEOUT_MS = 120_000;
    public static final int DNS_TCP_FRAME_TIMEOUT_MS = 10_000;
    public static final int DNS_TCP_WRITE_TIMEOUT_MS = 10_000;
    public static final int UDP_ASSOCIATION_IDLE_TIMEOUT_MS = 60_000;
    public static final int WORKER_STOP_TIMEOUT_MS = 2_000;

    public static final int NATIVE_SESSION_LIMIT = 128;
    public static final int NATIVE_UDP_IDLE_TIMEOUT_MS = 60_000;
    public static final int VPN_INTERFACE_MAXIMUM_TRANSMISSION_UNIT_BYTES = 1_500;

    public static final int DNS_QUERY_TIMEOUT_MS = 2_500;
    public static final int DNS_UDP_MAXIMUM_REPLY_BYTES = VPN_INTERFACE_MAXIMUM_TRANSMISSION_UNIT_BYTES - 20 - 8;
    public static final int DNS_WORKERS = 4;
    public static final int DNS_QUEUE_CAPACITY = 128;

    public static final int UDP_DESTINATION_CAPACITY = 64;
    public static final int UDP_DESTINATION_IDLE_MINUTES = 2;
}
