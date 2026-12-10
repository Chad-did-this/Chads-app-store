package com.chads.localvpn.forward;

import java.io.DataOutputStream;
import java.io.IOException;

final class SocksProtocolReplyWriter {

    private static final int SOCKS_PROTOCOL_VERSION = 5;
    private static final int SOCKS_RESERVED_REPLY_BYTE = 0;

    private SocksProtocolReplyWriter() {}

    static void sendSocksProtocolReply(DataOutputStream clientResponseOutput, int socksReplyCode,
            SocksEndpointAddress boundEndpoint) throws IOException {

        clientResponseOutput.write(new byte[]{SOCKS_PROTOCOL_VERSION, (byte) socksReplyCode, SOCKS_RESERVED_REPLY_BYTE});

        boundEndpoint.writeSocksEndpointAddress(clientResponseOutput);

        clientResponseOutput.flush();
    }
}
