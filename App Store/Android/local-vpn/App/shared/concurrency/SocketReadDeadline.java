package com.chads.localvpn.core.concurrency;

import java.io.FilterInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.net.Socket;
import java.net.SocketTimeoutException;
import java.util.concurrent.TimeUnit;

public final class SocketReadDeadline extends FilterInputStream {

    private final Socket socket;
    private final long deadlineNanoseconds;
    private final int previousReadTimeoutMilliseconds;
    private boolean deadlineActive = true;

    public SocketReadDeadline(InputStream input, Socket socket, int timeoutMilliseconds) throws IOException {

        super(input);

        if (timeoutMilliseconds <= 0) {
            throw new IllegalArgumentException("Positive socket read deadline required");
        }

        this.socket = socket;
        previousReadTimeoutMilliseconds = socket.getSoTimeout();
        deadlineNanoseconds = System.nanoTime() + TimeUnit.MILLISECONDS.toNanos(timeoutMilliseconds);
    }

    private void applyRemainingReadTime() throws IOException {

        if (!deadlineActive) {
            return;
        }

        long remainingNanoseconds = deadlineNanoseconds - System.nanoTime();

        if (remainingNanoseconds <= 0) {
            throw new SocketTimeoutException("Socket message read deadline expired");
        }

        int remainingMilliseconds = (int) Math.min(Integer.MAX_VALUE,
            1 + (remainingNanoseconds - 1) / TimeUnit.MILLISECONDS.toNanos(1));

        socket.setSoTimeout(remainingMilliseconds);
    }

    @Override
    public int read() throws IOException {

        applyRemainingReadTime();
        return in.read();
    }

    @Override
    public int read(byte[] bytes, int offset, int length) throws IOException {

        applyRemainingReadTime();
        return in.read(bytes, offset, length);
    }

    public void finishReadDeadline() throws IOException {

        applyRemainingReadTime();
        deadlineActive = false;
        socket.setSoTimeout(previousReadTimeoutMilliseconds);
    }
}
