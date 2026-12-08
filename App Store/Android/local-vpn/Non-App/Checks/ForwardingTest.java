import com.chads.localvpn.forward.*;
import java.net.*;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.concurrent.*;

public class ForwardingTest {
    private static final InetAddress LOOP;
    static {try {LOOP=InetAddress.getByName("127.0.0.1");}catch(Exception e){throw new RuntimeException(e);}}
    private static final SocketProtection PROTECTION=new SocketProtection(){
        public boolean protect(Socket s){return true;}
        public boolean protect(DatagramSocket s){return true;}
    };
    private static Socket login(LocalSocksServer server,String password) throws Exception {
        Socket s=new Socket(LOOP,server.port());s.setSoTimeout(4000);
        DataOutputStream out=new DataOutputStream(s.getOutputStream()); DataInputStream in=new DataInputStream(s.getInputStream());
        out.write(new byte[]{5,1,2});assert in.readUnsignedByte()==5;assert in.readUnsignedByte()==2;
        byte[] user="localvpn".getBytes(StandardCharsets.US_ASCII),pass=password.getBytes(StandardCharsets.US_ASCII);
        out.writeByte(1);out.writeByte(user.length);out.write(user);out.writeByte(pass.length);out.write(pass);out.flush();
        assert in.readUnsignedByte()==1;int status=in.readUnsignedByte();
        if(!password.equals(server.password())) {assert status==1;s.close();return null;}
        assert status==0;return s;
    }
    private static SocksAddress command(Socket s,int cmd,int port,int expected) throws Exception {
        DataInputStream in=new DataInputStream(s.getInputStream());DataOutputStream out=new DataOutputStream(s.getOutputStream());
        out.write(new byte[]{5,(byte)cmd,0});new SocksAddress(LOOP,port).write(out);out.flush();
        assert in.readUnsignedByte()==5;assert in.readUnsignedByte()==expected;assert in.readUnsignedByte()==0;return SocksAddress.read(in);
    }
    public static void main(String[] args) throws Exception {
        DestinationRules rules=new DestinationRules("port:443 192.0.2.1 ::1");
        assert rules.blocks(LOOP,443);assert !rules.blocks(LOOP,80);assert rules.blocks(InetAddress.getByName("192.0.2.1"),80);assert rules.blocks(InetAddress.getByName("::1"),80);
        try {new DestinationRules("port:99999");throw new AssertionError();}catch(IllegalArgumentException expected){}
        ForwardingPolicy policy=new ForwardingPolicy("example.com","port:443","1.1.1.1",PROTECTION,(a,b)->{});
        byte[] query={1,2,1,0,0,1,0,0,0,0,0,0,7,'e','x','a','m','p','l','e',3,'c','o','m',0,0,1,0,1};
        assert (policy.dns(query)[3]&15)==3;
        ExecutorService executor=Executors.newCachedThreadPool();
        try(LocalSocksServer server=new LocalSocksServer(PROTECTION,policy);ServerSocket echo=new ServerSocket(0,1,LOOP);DatagramSocket udp=new DatagramSocket(0,LOOP)) {
            assert login(server,"bad-password")==null;
            try(Socket blocked=login(server,server.password())) {command(blocked,1,443,2);}
            Future<?> tcp=executor.submit(()->{try(Socket c=echo.accept()){byte[] b=c.getInputStream().readNBytes(4);c.getOutputStream().write(b);c.shutdownOutput();}catch(IOException e){throw new RuntimeException(e);}});
            try(Socket client=login(server,server.password())) {command(client,1,echo.getLocalPort(),0);client.getOutputStream().write(new byte[]{1,2,3,4});client.shutdownOutput();assert Arrays.equals(client.getInputStream().readNBytes(4),new byte[]{1,2,3,4});}
            tcp.get(5,TimeUnit.SECONDS);
            Future<?> udpEcho=executor.submit(()->{try{DatagramPacket p=new DatagramPacket(new byte[128],128);udp.receive(p);udp.send(p);}catch(IOException e){throw new RuntimeException(e);}});
            try(Socket control=login(server,server.password());DatagramSocket client=new DatagramSocket(0,LOOP)) {
                client.setSoTimeout(4000);SocksAddress relay=command(control,3,client.getLocalPort(),0);
                ByteArrayOutputStream bytes=new ByteArrayOutputStream();DataOutputStream out=new DataOutputStream(bytes);out.writeShort(0);out.writeByte(0);new SocksAddress(LOOP,udp.getLocalPort()).write(out);out.write(new byte[]{9,8,7});byte[] frame=bytes.toByteArray();
                client.send(new DatagramPacket(frame,frame.length,relay.address,relay.port));DatagramPacket response=new DatagramPacket(new byte[128],128);client.receive(response);assert Arrays.equals(frame,Arrays.copyOf(response.getData(),response.getLength()));
            }
            udpEcho.get(5,TimeUnit.SECONDS);
            assert server.sent.get()>=7;assert server.received.get()>=7;
        } finally {executor.shutdownNow();}
        System.out.println("Forwarding tests passed: destination rules, DNS block, proxy authentication, TCP echo, UDP echo, byte counters");
    }
}
