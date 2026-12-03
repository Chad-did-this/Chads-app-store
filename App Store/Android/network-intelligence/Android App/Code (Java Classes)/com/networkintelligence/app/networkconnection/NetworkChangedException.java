package com.networkintelligence.app.networkconnection;

import java.io.IOException;

public final class NetworkChangedException extends IOException {
    public NetworkChangedException() {
        super("Wi-Fi changed. Refresh the connection to continue.");
    }
}
