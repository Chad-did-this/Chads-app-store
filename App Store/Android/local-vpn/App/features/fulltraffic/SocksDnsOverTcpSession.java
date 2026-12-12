package com.chads.localvpn.forward;

import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.io.EOFException;
import java.net.Socket;
import com.chads.localvpn.core.concurrency.SocketReadDeadline;
import com.chads.localvpn.data.NetworkLimits;
import com.chads.localvpn.core.concurrency.SocketWriteDeadline;
import com.chads.localvpn.core.resources.SessionResourceRegistry;
import java.util.concurrent.CompletableFuture;
import java.util.function.Supplier;

public final class SocksDnsOverTcpSession {

    private static final int MINIMUM_DNS_MESSAGE_BYTES = 17;

    private SocksDnsOverTcpSession() {}

    public static void processDnsOverTcpSession(DataInputStream clientDnsInput, DataOutputStream clientDnsOutput,
        TrafficForwardingPolicy trafficForwardingPolicy) throws IOException {

        processDnsOverTcpSession(clientDnsInput, clientDnsOutput, trafficForwardingPolicy, null,
            NetworkLimits.DNS_TCP_FRAME_TIMEOUT_MS);
    }

    public static void processDnsOverTcpSession(DataInputStream clientDnsInput, DataOutputStream clientDnsOutput,
            TrafficForwardingPolicy trafficForwardingPolicy, Socket clientSocket, int frameTimeoutMilliseconds) throws IOException {

        if (clientSocket == null) {
            processDnsOverTcpSession(clientDnsInput, clientDnsOutput, trafficForwardingPolicy, null,
                frameTimeoutMilliseconds, frameTimeoutMilliseconds, () -> CompletableFuture.completedFuture(null));
            return;
        }

        try (SessionResourceRegistry standaloneClientResources = new SessionResourceRegistry()) {
            standaloneClientResources.registerOwnedSessionResource(clientSocket);
            processDnsOverTcpSession(clientDnsInput, clientDnsOutput, trafficForwardingPolicy, clientSocket,
                frameTimeoutMilliseconds, frameTimeoutMilliseconds, standaloneClientResources::requestResourceCleanup);
        }
    }

    public static void processDnsOverTcpSession(DataInputStream clientDnsInput, DataOutputStream clientDnsOutput,
            TrafficForwardingPolicy trafficForwardingPolicy, Socket clientSocket, int frameTimeoutMilliseconds,
            int writeTimeoutMilliseconds, Supplier<CompletableFuture<Void>> requestClientCancellation) throws IOException {

        while (true) {
            byte[] dnsQueryBytes = clientSocket == null ? readDnsQueryFrame(clientDnsInput)
                : readDnsQueryFrame(clientDnsInput, clientSocket, frameTimeoutMilliseconds);

            byte[] dnsResponseBytes = trafficForwardingPolicy.resolveDnsQueryWithBlockingRules(dnsQueryBytes);

            if (clientSocket == null) {
                writeDnsResponseFrame(clientDnsOutput, dnsResponseBytes);
            } else {
                SocketWriteDeadline.performWrite(writeTimeoutMilliseconds,
                    () -> writeDnsResponseFrame(clientDnsOutput, dnsResponseBytes), () -> {
                        trafficForwardingPolicy.recordNetworkFailure(NetworkFailureReason.DNS_CLIENT_WRITE_TIMEOUT);
                        return requestClientCancellation.get();
                    });
            }

            trafficForwardingPolicy.recordDnsReplyWritten(dnsResponseBytes.length);
        }
    }

    private static byte[] readDnsQueryFrame(DataInputStream clientDnsInput, Socket clientSocket,
            int frameTimeoutMilliseconds) throws IOException {

        int lengthHighByte = clientDnsInput.read();

        if (lengthHighByte < 0) {
            throw new EOFException("DNS client finished sending");
        }

        SocketReadDeadline frameInput = new SocketReadDeadline(clientDnsInput, clientSocket, frameTimeoutMilliseconds);
        DataInputStream framedDnsInput = new DataInputStream(frameInput);
        int dnsQueryLength = (lengthHighByte << 8) | framedDnsInput.readUnsignedByte();

        if (dnsQueryLength < MINIMUM_DNS_MESSAGE_BYTES) {
            throw new IOException("Invalid DNS message length");
        }

        byte[] dnsQueryBytes = new byte[dnsQueryLength];
        framedDnsInput.readFully(dnsQueryBytes);
        frameInput.finishReadDeadline();
        return dnsQueryBytes;
    }

    private static byte[] readDnsQueryFrame(DataInputStream clientDnsInput) throws IOException {

        int dnsQueryLength = clientDnsInput.readUnsignedShort();

        if (dnsQueryLength < MINIMUM_DNS_MESSAGE_BYTES) {
            throw new IOException("Invalid DNS message length");
        }

        byte[] dnsQueryBytes = new byte[dnsQueryLength];

        clientDnsInput.readFully(dnsQueryBytes);

        return dnsQueryBytes;
    }

    private static void writeDnsResponseFrame(DataOutputStream clientDnsOutput, byte[] dnsResponseBytes) throws IOException {

        clientDnsOutput.writeShort(dnsResponseBytes.length);
        clientDnsOutput.write(dnsResponseBytes);
        clientDnsOutput.flush();
    }
}
