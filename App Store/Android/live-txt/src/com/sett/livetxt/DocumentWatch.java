package com.sett.livetxt;

import android.content.ContentResolver;
import android.database.ContentObserver;
import android.database.Cursor;
import android.net.Uri;
import android.os.Handler;
import android.os.Looper;
import android.provider.OpenableColumns;
import java.io.InputStream;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.ScheduledFuture;
import java.util.concurrent.TimeUnit;

/** Listen for saves, and reopen the URI even when a local editor sends no notifications. */
final class DocumentWatch implements Runnable {
    interface Listener {
        void display(String name, String text, String error);
    }

    private final ContentResolver files;
    private final Uri uri;
    private final TextFile.Samples samples;
    private final Listener listener;
    private final Handler main = new Handler(Looper.getMainLooper());
    private final ScheduledExecutorService worker = Executors.newSingleThreadScheduledExecutor();
    private ScheduledFuture<?> pending;
    private final ContentObserver observer = new ContentObserver(main) {
        @Override public void onChange(boolean self) { schedule(85); }
    };
    private boolean registered;
    private String name;
    private volatile boolean closed;
    private boolean first = true, recovering;

    DocumentWatch(ContentResolver files, Uri uri, String previous, Listener listener) {
        this.files = files;
        this.uri = uri;
        this.listener = listener;
        samples = new TextFile.Samples(previous);
    }

    void start() {
        try {
            files.registerContentObserver(uri,false,observer);
            registered = true;
        } catch (RuntimeException unsupported) { /* Reads still work without notifications. */ }
        refresh();
    }

    void refresh() { schedule(0); }

    // One worker and at most one pending read. Notifications can advance, never
    // postpone, the next poll. A burst of notifications cannot build a backlog.
    private synchronized void schedule(long delay) {
        if (closed) return;
        if (pending != null && !pending.isDone()) {
            if (pending.getDelay(TimeUnit.MILLISECONDS) <= delay) return;
            pending.cancel(false);
        }
        pending = worker.schedule(this,delay,TimeUnit.MILLISECONDS);
    }

    synchronized void close() {
        closed = true;
        worker.shutdownNow();
        if (registered) {
            try { files.unregisterContentObserver(observer); }
            catch (RuntimeException ignored) { /* Provider already gone. */ }
            registered = false;
        }
        main.removeCallbacksAndMessages(null);
    }

    private String title() {
        try (Cursor c = files.query(uri, new String[]{OpenableColumns.DISPLAY_NAME}, null, null, null)) {
            if (c != null && c.moveToFirst()) {
                String val = c.getString(0);
                if (val != null && !val.isEmpty()) return val;
            }
        } catch (RuntimeException ignored) { /* A provider can support reading but not queries. */ }
        return "Text file";
    }

    private void report(String body, String error) {
        main.post(() -> { if (!closed) listener.display(name, body, error); });
    }

    @Override public void run() {
        synchronized (this) {
            pending = null;
            if (closed) return;
        }
        if (name == null) name = title();
        long delay;
        try (InputStream in = files.openInputStream(uri)) {
            boolean changed = samples.offer(TextFile.read(in));
            if (!samples.confirming() && (changed || first || recovering)) {
                report(samples.shown, null);
                first = recovering = false;
            }
            int size = samples.shown == null ? 0 : samples.shown.length();
            delay = samples.confirming() ? 120 : size > 512000 ? 2300 : 600;
        } catch (Exception e) {
            samples.reset();
            boolean invalid = e instanceof TextFile.TooLarge || e instanceof TextFile.NotText;
            if (!recovering) {
                report(null, e instanceof TextFile.TooLarge ? "Over 4 MB. Open a smaller file."
                      : e instanceof TextFile.NotText ? "Choose a plain text file."
                      : e instanceof SecurityException ? "Access lost. Open the file again."
                      : "File unavailable. Retrying…");
            }
            recovering = true;
            delay = invalid ? 12000 : 2800;
        }
        schedule(delay);
    }
}
