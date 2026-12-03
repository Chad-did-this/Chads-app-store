package com.networkintelligence.app.internetdiagnostics;

import com.networkintelligence.app.backgroundtasks.CancellationToken;

import java.io.ByteArrayOutputStream;
import java.io.EOFException;
import java.io.IOException;
import java.io.InputStream;
import java.net.SocketTimeoutException;

public final class ResponseReader {
    private ResponseReader() {
    }


    public static byte[] readLimited(
        InputStream stream,
        int byteLimit,
        long deadlineNanos,
        CancellationToken cancellation,
        NetworkCheck checkNetwork
    ) throws IOException {
        if (byteLimit < 1) {
            throw new IllegalArgumentException("The response limit must be positive.");
        }

        ByteArrayOutputStream output = new ByteArrayOutputStream();
        byte[] buffer = new byte[Math.min(1024, byteLimit)];

        while (true) {
            checkState(deadlineNanos, cancellation, checkNetwork);
            int bytesRead = stream.read(buffer, 0, Math.min(buffer.length, byteLimit - output.size() + 1));
            checkState(deadlineNanos, cancellation, checkNetwork);

            if (bytesRead == -1) {
                return output.toByteArray();
            }

            if (output.size() + bytesRead > byteLimit) {
                throw new IOException("The response exceeded its size limit.");
            }

            output.write(buffer, 0, bytesRead);
        }
    }


    public static int readExactly(
        InputStream stream,
        int expectedBytes,
        long deadlineNanos,
        CancellationToken cancellation,
        NetworkCheck checkNetwork
    ) throws IOException {
        if (expectedBytes < 1) {
            throw new IllegalArgumentException("The download size must be positive.");
        }

        int totalBytes = 0;
        byte[] buffer = new byte[Math.min(8192, expectedBytes)];

        while (totalBytes < expectedBytes) {
            checkState(deadlineNanos, cancellation, checkNetwork);
            int bytesRead = stream.read(buffer, 0, Math.min(buffer.length, expectedBytes - totalBytes));
            checkState(deadlineNanos, cancellation, checkNetwork);

            if (bytesRead == -1) {
                throw new EOFException("The download ended before the requested size arrived.");
            }

            totalBytes += bytesRead;
        }

        return totalBytes;
    }


    private static void checkState(
        long deadlineNanos,
        CancellationToken cancellation,
        NetworkCheck checkNetwork
    ) throws IOException {
        cancellation.throwIfCancelled();
        checkNetwork.run();

        if (System.nanoTime() - deadlineNanos >= 0) {
            throw new SocketTimeoutException("The diagnostic time limit was reached.");
        }
    }


    public interface NetworkCheck {
        void run() throws IOException;
    }
}
