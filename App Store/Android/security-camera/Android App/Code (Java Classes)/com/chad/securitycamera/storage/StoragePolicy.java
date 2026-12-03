package com.chad.securitycamera.storage;

public final class StoragePolicy {
    public static final long MIB = 1024L * 1024L;
    public static final long SEGMENT_MAX = 16 * MIB;
    public static final long FREE_RESERVE = 256 * MIB;

    private StoragePolicy() {}

    public static long limitBytes(int limitMiB) {
        if (limitMiB != 250 && limitMiB != 1024 && limitMiB != 4096) {
            throw new IllegalArgumentException("Invalid storage budget");
        }
        return limitMiB * MIB;
    }

    public static boolean enoughRoom(long completedBytes, long freeBytes, long budget, long pending) {
        return completedBytes >= 0 && freeBytes >= 0 && pending >= 0 &&
                completedBytes <= budget - pending && freeBytes >= FREE_RESERVE + pending;
    }
}
