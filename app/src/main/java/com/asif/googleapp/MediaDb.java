package com.asif.googleapp;

import android.content.ContentValues;
import android.content.Context;
import android.database.Cursor;
import android.database.sqlite.SQLiteDatabase;
import android.database.sqlite.SQLiteOpenHelper;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * Local SQLite index of photos: filename, date, folder, plus OCR text and tags for search.
 * OCR and tags columns are reserved for the OCR and Gemini tagging steps; they are empty for now.
 */
final class MediaDb extends SQLiteOpenHelper {

    private static final String NAME = "gallery_index.db";
    private static final int VERSION = 1;
    private static MediaDb instance;

    private MediaDb(Context ctx) {
        super(ctx, NAME, null, VERSION);
    }

    static synchronized MediaDb get(Context ctx) {
        if (instance == null) {
            instance = new MediaDb(ctx.getApplicationContext());
        }
        return instance;
    }

    @Override
    public void onCreate(SQLiteDatabase db) {
        db.execSQL("CREATE TABLE photos (uri TEXT PRIMARY KEY, name TEXT, folder TEXT, "
                + "date_added INTEGER, is_video INTEGER, tags TEXT DEFAULT '', ocr TEXT DEFAULT '')");
        db.execSQL("CREATE INDEX idx_folder_day ON photos(folder, date_added)");
    }

    @Override
    public void onUpgrade(SQLiteDatabase db, int oldVersion, int newVersion) {
        db.execSQL("DROP TABLE IF EXISTS photos");
        onCreate(db);
    }

    /** Mirrors the MediaStore scan into the table; removes rows for files that no longer exist. */
    void sync(List<MediaItem> all) {
        SQLiteDatabase db = getWritableDatabase();
        db.beginTransaction();
        try {
            Set<String> present = new HashSet<>();
            for (MediaItem m : all) {
                present.add(m.key());
                ContentValues v = new ContentValues();
                v.put("uri", m.key());
                v.put("name", m.name);
                v.put("folder", m.folderPath);
                v.put("date_added", m.dateAdded);
                v.put("is_video", m.isVideo ? 1 : 0);
                if (db.update("photos", v, "uri=?", new String[]{m.key()}) == 0) {
                    db.insert("photos", null, v);
                }
            }
            List<String> stale = new ArrayList<>();
            try (Cursor c = db.rawQuery("SELECT uri FROM photos", null)) {
                while (c.moveToNext()) {
                    String u = c.getString(0);
                    if (!present.contains(u)) {
                        stale.add(u);
                    }
                }
            }
            for (String u : stale) {
                db.delete("photos", "uri=?", new String[]{u});
            }
            db.setTransactionSuccessful();
        } finally {
            db.endTransaction();
        }
    }

    /** Saves OCR text and tags for one photo (hook for the next steps). */
    void annotate(String uri, String tags, String ocr) {
        ContentValues v = new ContentValues();
        v.put("tags", tags);
        v.put("ocr", ocr);
        getWritableDatabase().update("photos", v, "uri=?", new String[]{uri});
    }

    /**
     * Photos matching the text in name, folder, tags or OCR text, plus every other photo
     * taken in the same folder on the same day as a match. Returns MediaStore URI keys.
     */
    Set<String> similarTo(String query) {
        Set<String> out = new HashSet<>();
        if (query == null || query.trim().isEmpty()) {
            return out;
        }
        SQLiteDatabase db = getReadableDatabase();
        String like = "%" + query.trim() + "%";
        Set<String> groups = new HashSet<>();
        try (Cursor c = db.rawQuery(
                "SELECT uri, folder, date_added FROM photos WHERE is_video=0 "
                        + "AND (name LIKE ? OR folder LIKE ? OR tags LIKE ? OR ocr LIKE ?)",
                new String[]{like, like, like, like})) {
            while (c.moveToNext()) {
                out.add(c.getString(0));
                groups.add(c.getString(1) + "\u0000" + (c.getLong(2) / 86400));
            }
        }
        for (String g : groups) {
            String[] p = g.split("\u0000", -1);
            try (Cursor e = db.rawQuery(
                    "SELECT uri FROM photos WHERE is_video=0 AND folder=? "
                            + "AND date_added/86400 = CAST(? AS INTEGER)",
                    new String[]{p[0], p[1]})) {
                while (e.moveToNext()) {
                    out.add(e.getString(0));
                }
            }
        }
        return out;
    }
}
