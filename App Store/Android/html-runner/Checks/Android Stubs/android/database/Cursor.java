package android.database;

import android.os.Bundle;

public interface Cursor extends AutoCloseable {
    boolean moveToFirst();
    boolean moveToNext();
    String getString(int column);
    int getColumnIndexOrThrow(String name);
    Bundle getExtras();
    void close();
}
