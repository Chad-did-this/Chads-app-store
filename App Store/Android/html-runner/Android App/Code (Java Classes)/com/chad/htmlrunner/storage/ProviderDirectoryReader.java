package com.chad.htmlrunner.storage;

import android.content.ContentResolver;
import android.database.ContentObserver;
import android.database.Cursor;
import android.net.Uri;
import android.os.Bundle;
import android.os.CancellationSignal;
import android.provider.DocumentsContract;
import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.TimeUnit;

final class ProviderDirectoryReader {
    private final ContentResolver resolver;
    private final CancellationSignal cancellation;
    private final long timeoutMilliseconds;

    ProviderDirectoryReader(ContentResolver resolver, CancellationSignal cancellation) {
        this(resolver, cancellation, 45000);
    }

    ProviderDirectoryReader(ContentResolver resolver, CancellationSignal cancellation, long timeoutMilliseconds) {
        this.resolver = resolver;
        this.cancellation = cancellation;
        this.timeoutMilliseconds = timeoutMilliseconds;
    }

    List<Entry> read(Uri children, String folder) throws IOException {
        final Object changed = new Object();
        final long[] revision = {0};
        ContentObserver observer = new ContentObserver(null) {
            @Override public void onChange(boolean selfChange) {
                synchronized (changed) {
                    revision[0]++;
                    changed.notifyAll();
                }
            }
        };

        boolean registered = false;
        long started = System.nanoTime();

        try {
            resolver.registerContentObserver(children, false, observer);
            registered = true;
            cancellation.setOnCancelListener(() -> observer.onChange(false));

            while (true) {
                checkCanceled();
                long before;
                synchronized (changed) { before = revision[0]; }

                try (Cursor cursor = resolver.query(children, columns(), null, null, null, cancellation)) {
                    if (cursor == null) throw new IOException("Cannot list folder: " + folder);
                    Bundle extras = cursor.getExtras();
                    String error = extras == null ? null : extras.getString(DocumentsContract.EXTRA_ERROR);
                    if (error != null && !error.isEmpty())
                        throw new IOException("Folder provider error in " + folder + ": " + error);

                    if (extras == null || !extras.getBoolean(DocumentsContract.EXTRA_LOADING, false))
                        return completeEntries(cursor);
                }

                long elapsed = TimeUnit.NANOSECONDS.toMillis(System.nanoTime() - started);
                long remaining = timeoutMilliseconds - elapsed;
                if (remaining <= 0)
                    throw new IOException("Timed out waiting for the complete folder: " + folder);

                synchronized (changed) {
                    checkCanceled();
                    if (revision[0] == before) changed.wait(Math.min(remaining, 1000));
                }
            }
        } catch (InterruptedException interrupted) {
            Thread.currentThread().interrupt();
            throw new IOException("Import canceled", interrupted);
        } finally {
            cancellation.setOnCancelListener(null);
            if (registered) resolver.unregisterContentObserver(observer);
        }
    }

    private List<Entry> completeEntries(Cursor cursor) throws IOException {
        int id = cursor.getColumnIndexOrThrow(DocumentsContract.Document.COLUMN_DOCUMENT_ID);
        int name = cursor.getColumnIndexOrThrow(DocumentsContract.Document.COLUMN_DISPLAY_NAME);
        int type = cursor.getColumnIndexOrThrow(DocumentsContract.Document.COLUMN_MIME_TYPE);
        List<Entry> entries = new ArrayList<>();

        while (cursor.moveToNext()) {
            checkCanceled();
            if (entries.size() >= 5000) throw new IOException("Folder has too many items");
            entries.add(new Entry(cursor.getString(id), cursor.getString(name), cursor.getString(type)));
        }

        return entries;
    }

    private void checkCanceled() throws IOException {
        cancellation.throwIfCanceled();
        if (Thread.currentThread().isInterrupted()) throw new IOException("Import canceled");
    }

    private static String[] columns() {
        return new String[]{
            DocumentsContract.Document.COLUMN_DOCUMENT_ID,
            DocumentsContract.Document.COLUMN_DISPLAY_NAME,
            DocumentsContract.Document.COLUMN_MIME_TYPE
        };
    }

    static final class Entry {
        final String id;
        final String name;
        final String type;

        Entry(String id, String name, String type) {
            this.id = id;
            this.name = name;
            this.type = type;
        }
    }
}
