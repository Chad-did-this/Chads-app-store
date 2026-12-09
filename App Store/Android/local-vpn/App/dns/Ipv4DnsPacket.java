package com.chads.localvpn.dns;

import java.util.Arrays;
import static com.chads.localvpn.dns.DnsMessage.*;

public final class Ipv4DnsPacket {
    private final byte[] request;
    private final int header;
    public final byte[] payload;
    private Ipv4DnsPacket(byte[] request, int header, byte[] payload) { this.request = request; this.header = header; this.payload = payload; }
    public static Ipv4DnsPacket parse(byte[] packet, int length) {
        if (packet == null || length < 28 || length > packet.length
                || (packet[0] >>> 4 & 15) != 4 || (packet[9] & 255) != 17) return null;
        int h = (packet[0] & 15) * 4, total = u16(packet, 2);
        if (h < 20 || h + 8 > length || total > length || (u16(packet, 6) & 0x3fff) != 0) return null;
        if ((packet[16]&255)!=10 || (packet[17]&255)!=77 || (packet[18]&255)!=0 || (packet[19]&255)!=2) return null;
        int udp = u16(packet, h + 4);
        if (u16(packet, h + 2) != 53 || udp < 8 || h + udp != total) return null;
        return new Ipv4DnsPacket(Arrays.copyOf(packet,total), h, Arrays.copyOfRange(packet,h+8,h+udp));
    }
    public byte[] response(byte[] dns) {
        byte[] packet = new byte[28 + dns.length];
        packet[0] = 0x45; packet[8] = 64; packet[9] = 17;
        put16(packet,2,packet.length);
        System.arraycopy(request,16,packet,12,4);
        System.arraycopy(request,12,packet,16,4);
        put16(packet,20,53); put16(packet,22,u16(request,header)); put16(packet,24,8+dns.length);
        System.arraycopy(dns,0,packet,28,dns.length);
        put16(packet,10,checksum(packet,0,20));
        return packet;
    }
    private static int checksum(byte[] data, int start, int length) {
        long sum = 0;
        for (int i=start;i<start+length;i+=2) sum += u16(data,i);
        while ((sum >>> 16) != 0) sum = (sum & 65535) + (sum >>> 16);
        return (int)(~sum)&65535;
    }
}
