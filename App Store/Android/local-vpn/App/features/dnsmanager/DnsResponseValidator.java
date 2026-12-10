package com.chads.localvpn.dns;

import java.io.IOException;

public final class DnsResponseValidator {
    private DnsResponseValidator() {}

    public static int question(byte[] request, byte[] response) throws IOException {
        DnsQueryMessage query = DnsQueryMessage.parse(request);
        if (query == null || response == null || response.length < 17 || response.length > 65535
                || (response[2] & 128) == 0 || (response[2] & 120) != (request[2] & 120)
                || DnsQueryMessage.u16(response, 0) != DnsQueryMessage.u16(request, 0)
                || DnsQueryMessage.u16(response, 4) != 1) {
            throw new IOException("DNS response header mismatch");
        }
        DnsWireFormatName name = DnsWireFormatName.read(response, 12);
        if (name == null || name.end + 4 > response.length || !query.questionName.same(name)
                || DnsQueryMessage.u16(response, name.end) != query.type
                || DnsQueryMessage.u16(response, name.end + 2) != query.questionClass) {
            throw new IOException("DNS response question mismatch");
        }
        return name.end + 4;
    }

    public static void complete(byte[] request, byte[] response) throws IOException {
        int cursor = question(request, response);
        if ((response[2] & 2) != 0) throw new IOException("Incomplete DNS response");
        int records = DnsQueryMessage.u16(response, 6) + DnsQueryMessage.u16(response, 8)
            + DnsQueryMessage.u16(response, 10);
        for (int index = 0; index < records; index++) {
            DnsWireFormatName owner = DnsWireFormatName.read(response, cursor);
            if (owner == null || owner.end + 10 > response.length) {
                throw new IOException("Invalid DNS record header");
            }
            int type = DnsQueryMessage.u16(response, owner.end);
            int recordClass = DnsQueryMessage.u16(response, owner.end + 2);
            int size = DnsQueryMessage.u16(response, owner.end + 8);
            cursor = owner.end + 10;
            int end = cursor + size;
            if (end > response.length) throw new IOException("Invalid DNS record size");
            if (recordClass == 1 && ((type == 1 && size != 4) || (type == 28 && size != 16))) {
                throw new IOException("Invalid DNS address record size");
            }
            if (type == 2 || type == 5 || type == 12) {
                DnsWireFormatName target = DnsWireFormatName.read(response, cursor);
                if (target == null || target.end != end) throw new IOException("Invalid DNS name record");
            }
            cursor = end;
        }
        if (cursor != response.length) throw new IOException("Unaccounted DNS trailing data");
    }
}
