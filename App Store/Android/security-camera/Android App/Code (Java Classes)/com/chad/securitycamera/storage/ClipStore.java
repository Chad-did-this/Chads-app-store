package com.chad.securitycamera.storage;

import android.content.Context;
import java.io.File;
import java.io.IOException;
import java.text.SimpleDateFormat;
import java.util.Arrays;
import java.util.Comparator;
import java.util.Date;
import java.util.Locale;
import java.util.UUID;

public final class ClipStore {
    private final File folder;

    public ClipStore(Context context) {
        folder = new File(context.getFilesDir(), "Recordings");
    }

    public void cleanInterrupted() throws IOException {
        ensureFolder();
        File[] files = folder.listFiles((dir, name) -> name.endsWith(".partial"));
        if (files == null) throw new IOException("Cannot read recording folder");
        for (File file : files) {
            if (!file.delete()) throw new IOException("Cannot clear interrupted recording");
        }
    }

    public File[] clips() {
        File[] files = folder.listFiles((dir, name) -> name.endsWith(".mp4"));
        if (files == null) return new File[0];
        Arrays.sort(files, Comparator.comparingLong(File::lastModified).thenComparing(File::getName));
        return files;
    }

    public long totalBytes() {
        long total = 0;
        for (File file : clips()) total += file.length();
        return total;
    }

    public void makeRoom(long budget, long pending) throws IOException {
        ensureFolder();

        for (File oldest : clips()) {
            if (StoragePolicy.enoughRoom(totalBytes(), folder.getUsableSpace(), budget, pending)) break;
            if (!oldest.delete()) throw new IOException("Unable to prune old recordings");
        }

        if (!StoragePolicy.enoughRoom(totalBytes(), folder.getUsableSpace(), budget, pending)) {
            throw new IOException("Not enough free storage for a safe recording");
        }
    }

    public File newPartial(boolean front) throws IOException {
        ensureFolder();
        String stamp = new SimpleDateFormat("yyyy-MM-dd_HH-mm-ss", Locale.US).format(new Date());
        File file = new File(folder, stamp + (front ? "_front_" : "_rear_") + UUID.randomUUID() + ".partial");
        if (!file.createNewFile()) throw new IOException("Cannot create recording");
        return file;
    }

    public boolean finish(File file, boolean valid) {
        if (file == null) return false;
        if (!valid || file.length() <= 0) {
            file.delete();
            return false;
        }
        File complete = new File(folder, file.getName().replace(".partial", ".mp4"));
        if (file.renameTo(complete)) return true;
        file.delete();
        return false;
    }

    private void ensureFolder() throws IOException {
        if (!folder.isDirectory() && !folder.mkdirs()) {
            throw new IOException("Cannot create recording folder");
        }
    }
}
