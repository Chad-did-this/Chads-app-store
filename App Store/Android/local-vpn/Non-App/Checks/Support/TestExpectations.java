package checks.support;

import java.util.Arrays;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicLong;
import java.util.concurrent.locks.LockSupport;

public final class TestExpectations {
    private TestExpectations() {}

    public static void require(boolean condition, String message) {
        if (!condition) {
            throw new AssertionError(message);
        }
    }

    public static void equal(long expected, long actual, String message) {
        require(expected == actual, message + ": expected " + expected + ", actual " + actual);
    }

    public static void equalBytes(byte[] expected, byte[] actual, String message) {
        require(Arrays.equals(expected, actual), message);
    }

    public static void counterEventually(long expected, AtomicLong counter, String message) {
        long deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(2);

        while (counter.get() < expected && System.nanoTime() < deadline) {
            LockSupport.parkNanos(TimeUnit.MILLISECONDS.toNanos(1));
        }

        equal(expected, counter.get(), message);
    }
}
