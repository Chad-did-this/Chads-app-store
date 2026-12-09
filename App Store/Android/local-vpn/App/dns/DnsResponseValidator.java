package com.chads.localvpn.dns;

import java.io.IOException;

public final class DnsResponseValidator {
    private DnsResponseValidator() {}

    public static int question(byte[] request, byte[] response) throws IOException {
        DnsMessage query = DnsMessage.parse(request);
        if (query == null || response == null || response.length < 17 || response.length > 65535
                || (response[2] & 128) == 0 || (response[2] & 120) != (request[2] & 120)
                || DnsMessage.u16(response, 0) != DnsMessage.u16(request, 0)
                || DnsMessage.u16(response, 4) != 1) {
            throw new IOException("DNS response header mismatch");
        }
        DnsName name = DnsName.read(response, 12);
        if (name == null || name.end + 4 > response.length || !query.questionName.same(name)
                || DnsMessage.u16(response, name.end) != query.type
                || DnsMessage.u16(response, name.end + 2) != query.questionClass) {
            throw new IOException("DNS response question mismatch");
        }
        return name.end + 4;
    }

    public static void complete(byte[] request, byte[] response) throws IOException {
        int cursor = question(request, response);
        if ((response[2] & 2) != 0) throw new IOException("Incomplete DNS response");
        int records = DnsMessage.u16(response, 6) + DnsMessage.u16(response, 8)
            + DnsMessage.u16(response, 10);
        for (int index = 0; index < records; index++) {
            DnsName owner = DnsName.read(response, cursor);
            if (owner == null || owner.end + 10 > response.length) {
                throw new IOException("Invalid DNS record header");
            }
            int type = DnsMessage.u16(response, owner.end);
            int recordClass = DnsMessage.u16(response, owner.end + 2);
            int size = DnsMessage.u16(response, owner.end + 8);
            cursor = owner.end + 10;
            int end = cursor + size;
            if (end > response.length) throw new IOException("Invalid DNS record size");
            if (recordClass == 1 && ((type == 1 && size != 4) || (type == 28 && size != 16))) {
                throw new IOException("Invalid DNS address record size");
            }
            if (type == 2 || type == 5 || type == 12) {
                DnsName target = DnsName.read(response, cursor);
                if (target == null || target.end != end) throw new IOException("Invalid DNS name record");
            }
            cursor = end;
        }
        if (cursor != response.length) throw new IOException("Unaccounted DNS trailing data");
    }
}
