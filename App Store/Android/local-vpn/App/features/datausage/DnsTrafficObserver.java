package com.chads.localvpn.data;

public interface DnsTrafficObserver {

    default void recordDnsPayloadBytes(DnsPayloadDirection direction, int payloadBytes) {}
}
