package android.content;

import android.database.ContentObserver;
import android.database.Cursor;
import android.net.Uri;
import android.os.CancellationSignal;
import java.io.IOException;
import java.io.InputStream;

public abstract class ContentResolver {
    public abstract Cursor query(Uri uri, String[] columns, String selection,
        String[] arguments, String order);
    public Cursor query(Uri uri, String[] columns, String selection, String[] arguments,
            String order, CancellationSignal cancellation) {
        cancellation.throwIfCanceled();
        return query(uri, columns, selection, arguments, order);
    }
    public abstract InputStream openInputStream(Uri uri) throws IOException;
    public void registerContentObserver(Uri uri, boolean descendants, ContentObserver observer) {}
    public void unregisterContentObserver(ContentObserver observer) {}
}
