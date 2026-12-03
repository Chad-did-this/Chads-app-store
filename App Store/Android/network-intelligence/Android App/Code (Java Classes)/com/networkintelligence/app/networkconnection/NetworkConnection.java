package com.networkintelligence.app.networkconnection;

import com.networkintelligence.app.backgroundtasks.CancellationToken;

import java.io.IOException;
import java.net.Socket;
import java.net.URL;
import javax.net.ssl.HttpsURLConnection;

public interface NetworkConnection {
    long ipv4Address();

    int prefixLength();

    String gatewayAddress();

    boolean isCurrent();

    Socket createSocket() throws IOException;

    HttpsURLConnection openHttpsConnection(URL address) throws IOException;


    default void requireCurrent(CancellationToken cancellation) throws IOException {
        cancellation.throwIfCancelled();

        if (!isCurrent()) {
            throw new NetworkChangedException();
        }
    }
}
