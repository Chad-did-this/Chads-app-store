package checks.support;

import com.chads.localvpn.forward.LocalSocksServer;
import com.chads.localvpn.forward.SocksEndpointAddress;
import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.net.Socket;
import java.nio.charset.StandardCharsets;

public final class SocksTestClient implements AutoCloseable {
    private final Socket socket;
    private final DataInputStream input;
    private final DataOutputStream output;

    public SocksTestClient(LocalSocksServer server) throws IOException {
        socket = new Socket();
        socket.connect(new java.net.InetSocketAddress(ProxyFixture.loopback(), server.getProxyListeningPort()), 3000);
        socket.setSoTimeout(3000);
        input = new DataInputStream(socket.getInputStream());
        output = new DataOutputStream(socket.getOutputStream());
    }

    public int authenticate(String password) throws IOException {
        output.write(new byte[] {5, 1, 2});
        output.flush();
        TestExpectations.equal(5, input.readUnsignedByte(), "SOCKS version");
        TestExpectations.equal(2, input.readUnsignedByte(), "Authentication method");

        byte[] user = "localvpn".getBytes(StandardCharsets.US_ASCII);
        byte[] secret = password.getBytes(StandardCharsets.US_ASCII);
        output.writeByte(1);
        output.writeByte(user.length);
        output.write(user);
        output.writeByte(secret.length);
        output.write(secret);
        output.flush();

        TestExpectations.equal(1, input.readUnsignedByte(), "Authentication version");
        return input.readUnsignedByte();
    }

    public SocksEndpointAddress request(int command, int port, int expectedReply) throws IOException {
        output.write(new byte[] {5, (byte) command, 0});
        new SocksEndpointAddress(ProxyFixture.loopback(), port).writeSocksEndpointAddress(output);
        output.flush();

        TestExpectations.equal(5, input.readUnsignedByte(), "Reply version");
        TestExpectations.equal(expectedReply, input.readUnsignedByte(), "Reply status");
        TestExpectations.equal(0, input.readUnsignedByte(), "Reply reserved byte");
        return SocksEndpointAddress.readSocksEndpointAddress(input);
    }

    public DataInputStream input() {
        return input;
    }

    public DataOutputStream output() {
        return output;
    }

    public void finishSending() throws IOException {
        socket.shutdownOutput();
    }

    public void close() throws IOException {
        socket.close();
    }
}
