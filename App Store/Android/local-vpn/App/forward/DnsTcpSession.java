package com.chads.localvpn.forward;
import java.io.*;

public final class DnsTcpSession {
    public static void run(DataInputStream in, DataOutputStream out, ForwardingPolicy policy) throws IOException {
        while (true) {
            int size=in.readUnsignedShort();
            if(size<12 || size>4096) throw new IOException("Invalid DNS message length");
            byte[] request=new byte[size]; in.readFully(request);
            byte[] response=policy.dns(request);
            out.writeShort(response.length); out.write(response); out.flush();
        }
    }
}
