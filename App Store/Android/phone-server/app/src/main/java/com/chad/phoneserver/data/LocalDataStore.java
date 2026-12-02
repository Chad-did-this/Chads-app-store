package com.chad.phoneserver.data;

import android.content.ContentValues;
import android.content.Context;
import android.database.Cursor;
import android.database.sqlite.SQLiteDatabase;
import android.database.sqlite.SQLiteOpenHelper;

public final class LocalDataStore extends SQLiteOpenHelper {
    public LocalDataStore(Context context) { super(context,"server_data.db",null,1); }

    @Override public void onCreate(SQLiteDatabase db) {
        db.execSQL("CREATE TABLE entries (k TEXT PRIMARY KEY, v TEXT NOT NULL)");
    }

    @Override public void onUpgrade(SQLiteDatabase db,int oldVersion,int newVersion) {
        throw new IllegalStateException("Unsupported data migration");
    }

    public synchronized String get(String key) {
        try(Cursor cursor=getReadableDatabase().rawQuery("SELECT v FROM entries WHERE k=?",new String[]{key})) {
            return cursor.moveToFirst()?cursor.getString(0):null;
        }
    }

    public synchronized boolean put(String key,String value) {
        SQLiteDatabase db=getWritableDatabase();
        db.beginTransaction();
        try {
            if(get(key)==null) {
                try(Cursor count=db.rawQuery("SELECT COUNT(*) FROM entries",null)) {
                    if(count.moveToFirst() && count.getInt(0)>=256) return false;
                }
            }
            ContentValues row=new ContentValues();
            row.put("k",key); row.put("v",value);
            if(db.insertWithOnConflict("entries",null,row,SQLiteDatabase.CONFLICT_REPLACE)<0) return false;
            db.setTransactionSuccessful();
            return true;
        } finally { db.endTransaction(); }
    }

    public synchronized boolean delete(String key) {
        return getWritableDatabase().delete("entries","k=?",new String[]{key})>0;
    }
}
