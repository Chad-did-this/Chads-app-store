package com.chad.rammanager.history;

import android.content.ContentValues;
import android.content.Context;
import android.database.Cursor;
import android.database.sqlite.SQLiteDatabase;
import android.database.sqlite.SQLiteOpenHelper;
import android.app.ActivityManager;
import com.chad.rammanager.diagnostics.DeviceConditions;
import java.util.ArrayList;
import java.util.List;

public final class HistoryStore extends SQLiteOpenHelper {
    private static final int MAX_ROWS = 2880;

    public HistoryStore(Context context) {
        super(context, "ram_history.db", null, 1);
    }


    @Override public void onCreate(SQLiteDatabase db) {
        db.execSQL("CREATE TABLE history (id INTEGER PRIMARY KEY AUTOINCREMENT, time INTEGER NOT NULL, session TEXT NOT NULL, total INTEGER NOT NULL, available INTEGER NOT NULL, threshold INTEGER NOT NULL, low INTEGER NOT NULL, saver INTEGER NOT NULL, thermal INTEGER NOT NULL, temperature INTEGER NOT NULL, battery INTEGER NOT NULL, event TEXT NOT NULL)");
    }


    @Override public void onUpgrade(SQLiteDatabase db, int oldVersion, int newVersion) {
        throw new IllegalStateException("No database migration defined");
    }


    public void add(String session, ActivityManager.MemoryInfo memory, DeviceConditions.Snapshot conditions, String event) {
        SQLiteDatabase db = getWritableDatabase();
        ContentValues row = new ContentValues();
        row.put("time", System.currentTimeMillis());
        row.put("session", session);
        row.put("total", memory.totalMem);
        row.put("available", memory.availMem);
        row.put("threshold", memory.threshold);
        row.put("low", memory.lowMemory ? 1 : 0);
        row.put("saver", conditions.saver ? 1 : 0);
        row.put("thermal", conditions.thermal);
        row.put("temperature", conditions.temperature);
        row.put("battery", conditions.battery);
        row.put("event", event);
        db.beginTransaction();
        try {
            db.insertOrThrow("history", null, row);
            db.execSQL("DELETE FROM history WHERE id NOT IN (SELECT id FROM history ORDER BY id DESC LIMIT " + MAX_ROWS + ")");
            db.setTransactionSuccessful();
        } finally {
            db.endTransaction();
        }
    }


    public List<Row> recent(int limit) {
        List<Row> rows = new ArrayList<>();
        try (Cursor cursor = getReadableDatabase().rawQuery("SELECT time,session,total,available,threshold,low,saver,thermal,temperature,battery,event FROM history ORDER BY id DESC LIMIT ?", new String[]{Integer.toString(Math.max(1, Math.min(MAX_ROWS, limit)))})) {
            while (cursor.moveToNext()) rows.add(new Row(cursor));
        }
        return rows;
    }


    public void clear() {
        getWritableDatabase().delete("history", null, null);
    }


    public static final class Row {
        public final long time, total, available, threshold;
        public final String session, event;
        public final boolean low, saver;
        public final int thermal, temperature, battery;

        Row(Cursor c) {
            time = c.getLong(0);
            session = c.getString(1);
            total = c.getLong(2);
            available = c.getLong(3);
            threshold = c.getLong(4);
            low = c.getInt(5) != 0;
            saver = c.getInt(6) != 0;
            thermal = c.getInt(7);
            temperature = c.getInt(8);
            battery = c.getInt(9);
            event = c.getString(10);
        }
    }
}
