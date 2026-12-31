package com.asif.googleapp;

import android.content.ContentResolver;
import android.content.ContentUris;
import android.content.Context;
import android.database.Cursor;
import android.net.Uri;
import android.provider.MediaStore;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Set;

/**
 * In-memory index of every photo and video on the phone (all folder depths).
 * Items are grouped by the folder they sit in, so subfolders show up as their own folders.
 */
final class GalleryData {

    static final int MODE_PICTURES = 0;
    static final int MODE_VIDEOS = 1;
    static final int MODE_ALL = 2;

    private static final List<MediaItem> ITEMS = new ArrayList<>();
    private static volatile boolean loaded = false;

    private GalleryData() {
    }

    static boolean isLoaded() {
        return loaded;
    }

    /** Reads MediaStore for images and videos. Call off the UI thread. */
    static void scan(Context ctx) {
        List<MediaItem> all = new ArrayList<>();
        all.addAll(query(ctx, MediaStore.Images.Media.EXTERNAL_CONTENT_URI, false));
        all.addAll(query(ctx, MediaStore.Video.Media.EXTERNAL_CONTENT_URI, true));
        Collections.sort(all, (a, b) -> Long.compare(b.dateAdded, a.dateAdded));
        synchronized (ITEMS) {
            ITEMS.clear();
            ITEMS.addAll(all);
        }
        loaded = true;
        MediaDb.get(ctx).sync(all);
    }

    private static List<MediaItem> query(Context ctx, Uri base, boolean video) {
        List<MediaItem> out = new ArrayList<>();
        String[] projection = {
                MediaStore.MediaColumns._ID,
                MediaStore.MediaColumns.DISPLAY_NAME,
                MediaStore.MediaColumns.DATA,
                MediaStore.MediaColumns.DATE_ADDED,
                MediaStore.MediaColumns.SIZE
        };
        ContentResolver cr = ctx.getContentResolver();
        try (Cursor c = cr.query(base, projection, null, null, null)) {
            if (c == null) {
                return out;
            }
            int iId = c.getColumnIndexOrThrow(MediaStore.MediaColumns._ID);
            int iName = c.getColumnIndexOrThrow(MediaStore.MediaColumns.DISPLAY_NAME);
            int iPath = c.getColumnIndexOrThrow(MediaStore.MediaColumns.DATA);
            int iDate = c.getColumnIndexOrThrow(MediaStore.MediaColumns.DATE_ADDED);
            int iSize = c.getColumnIndexOrThrow(MediaStore.MediaColumns.SIZE);
            while (c.moveToNext()) {
                String path = c.getString(iPath);
                if (path == null) {
                    continue;
                }
                long id = c.getLong(iId);
                out.add(new MediaItem(id, video, c.getString(iName), path,
                        c.getLong(iDate), c.getLong(iSize),
                        ContentUris.withAppendedId(base, id)));
            }
        }
        return out;
    }

    static List<MediaItem> allPhotos() {
        List<MediaItem> out = new ArrayList<>();
        for (MediaItem m : snapshot()) {
            if (!m.isVideo) {
                out.add(m);
            }
        }
        return out;
    }

    /** Photos whose URI key is in the given set, newest first. */
    static List<MediaItem> photosWithKeys(Set<String> keys) {
        List<MediaItem> out = new ArrayList<>();
        for (MediaItem m : snapshot()) {
            if (!m.isVideo && keys.contains(m.key())) {
                out.add(m);
            }
        }
        return out;
    }

    static List<MediaItem> snapshot() {
        synchronized (ITEMS) {
            return new ArrayList<>(ITEMS);
        }
    }

    private static boolean matches(int mode, MediaItem m) {
        if (mode == MODE_PICTURES) {
            return !m.isVideo;
        }
        if (mode == MODE_VIDEOS) {
            return m.isVideo;
        }
        return true;
    }

    /** Folders that contain media for the given tab, newest first. */
    static List<Folder> folders(int mode) {
        LinkedHashMap<String, Folder> map = new LinkedHashMap<>();
        for (MediaItem m : snapshot()) {
            if (!matches(mode, m)) {
                continue;
            }
            Folder f = map.get(m.folderPath);
            if (f == null) {
                f = new Folder(m.folderPath, m.folderName());
                f.cover = m;
                map.put(m.folderPath, f);
            }
            if (m.isVideo) {
                f.videos++;
            } else {
                f.images++;
            }
        }
        return new ArrayList<>(map.values());
    }

    /** Media directly inside one folder, for the given tab. */
    static List<MediaItem> inFolder(String folderPath, int mode) {
        List<MediaItem> out = new ArrayList<>();
        for (MediaItem m : snapshot()) {
            if (m.folderPath.equals(folderPath) && matches(mode, m)) {
                out.add(m);
            }
        }
        return out;
    }

    /** Drops deleted items from the index so every screen stays in sync. */
    static void remove(List<MediaItem> gone) {
        Set<String> keys = new HashSet<>();
        for (MediaItem m : gone) {
            keys.add(m.key());
        }
        synchronized (ITEMS) {
            ITEMS.removeIf(m -> keys.contains(m.key()));
        }
    }

    static final class Folder {
        final String path;
        final String name;
        int images;
        int videos;
        MediaItem cover;

        Folder(String path, String name) {
            this.path = path;
            this.name = name.isEmpty() ? "(root)" : name;
        }

        String countsText() {
            StringBuilder sb = new StringBuilder();
            if (images > 0) {
                sb.append(images).append(images == 1 ? " photo" : " photos");
            }
            if (videos > 0) {
                if (sb.length() > 0) {
                    sb.append(" · ");
                }
                sb.append(videos).append(videos == 1 ? " video" : " videos");
            }
            return sb.toString();
        }
    }
}
