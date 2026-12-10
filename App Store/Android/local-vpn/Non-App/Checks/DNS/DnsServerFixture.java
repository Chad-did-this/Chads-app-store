package checks.dns;

import checks.support.ProxyFixture;
import checks.support.TestExpectations;
import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.net.DatagramPacket;
import java.net.DatagramSocket;
import java.net.InetSocketAddress;
import java.net.ServerSocket;
import java.net.Socket;
import java.util.Arrays;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;

public final class DnsServerFixture implements AutoCloseable {
    @FunctionalInterface public interface UdpAnswer { byte[] answer(byte[] request) throws Exception; }
    @FunctionalInterface public interface TcpAnswer { void answer(byte[] request, DataOutputStream output) throws Exception; }
    private final DatagramSocket udp;
    private final ServerSocket tcp;
    private final Thread udpWorker;
    private final Thread tcpWorker;
    private volatile Socket tcpPeer;
    private final CompletableFuture<byte[]> udpRequest = new CompletableFuture<>();
    private final CompletableFuture<byte[]> tcpRequest = new CompletableFuture<>();

    public DnsServerFixture(UdpAnswer udpAnswer, TcpAnswer tcpAnswer) throws IOException {
        this(udpAnswer, tcpAnswer, 1);
    }

    public DnsServerFixture(UdpAnswer udpAnswer, TcpAnswer tcpAnswer, int udpQueries) throws IOException {
        if (udpQueries <= 0) throw new IllegalArgumentException("Positive fixture query count required");
        tcp = tcpAnswer == null ? null : new ServerSocket(0, 1, ProxyFixture.loopback());
        udp = new DatagramSocket(tcp == null ? 0 : tcp.getLocalPort(), ProxyFixture.loopback());
        udp.setSoTimeout(4000);
        udpWorker = new Thread(() -> {
            try {
                for (int index = 0; index < udpQueries; index++) {
                    DatagramPacket packet = new DatagramPacket(new byte[65535], 65535);
                    udp.receive(packet);
                    byte[] request = Arrays.copyOf(packet.getData(), packet.getLength());
                    udpRequest.complete(request);
                    byte[] reply = udpAnswer.answer(request);
                    if (reply != null) udp.send(new DatagramPacket(reply, reply.length, packet.getSocketAddress()));
                }
            } catch (Exception error) { udpRequest.completeExceptionally(error); }
        }, "test-dns-udp");
        udpWorker.setDaemon(true);
        udpWorker.start();
        if (tcp == null) tcpWorker = null;
        else {
            tcp.setSoTimeout(4000);
            tcpWorker = new Thread(() -> {
                try (Socket peer = tcp.accept()) {
                    tcpPeer = peer;
                    peer.setSoTimeout(4000);
                    DataInputStream input = new DataInputStream(peer.getInputStream());
                    byte[] request = new byte[input.readUnsignedShort()];
                    input.readFully(request);
                    tcpRequest.complete(request);
                    tcpAnswer.answer(request, new DataOutputStream(peer.getOutputStream()));
                } catch (Exception error) { tcpRequest.completeExceptionally(error); }
            }, "test-dns-tcp");
            tcpWorker.setDaemon(true);
            tcpWorker.start();
        }
    }

    public InetSocketAddress endpoint() { return new InetSocketAddress(udp.getLocalAddress(), udp.getLocalPort()); }
    public byte[] awaitUdp() throws Exception { return udpRequest.get(2, TimeUnit.SECONDS); }
    public byte[] awaitTcp() throws Exception { return tcpRequest.get(2, TimeUnit.SECONDS); }
    public boolean tcpSeen() { return tcpRequest.isDone() && !tcpRequest.isCompletedExceptionally(); }

    public static byte[] response(byte[] query) {
        byte[] response = query.clone();
        response[2] = (byte) 0x81;
        response[3] = (byte) 0x80;
        return response;
    }

    public static byte[] truncated(byte[] query) {
        byte[] response = response(query);
        response[2] |= 2;
        return response;
    }

    public void close() throws Exception {
        udp.close();
        if (tcp != null) tcp.close();
        if (tcpPeer != null) tcpPeer.close();
        udpWorker.interrupt();
        udpWorker.join(2000);
        TestExpectations.require(!udpWorker.isAlive(), "DNS UDP fixture reclaimed");
        if (tcpWorker != null) {
            tcpWorker.interrupt();
            tcpWorker.join(2000);
            TestExpectations.require(!tcpWorker.isAlive(), "DNS TCP fixture reclaimed");
        }
    }
}
