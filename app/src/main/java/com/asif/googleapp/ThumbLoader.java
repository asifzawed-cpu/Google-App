package com.asif.googleapp;

import android.content.ContentResolver;
import android.content.Context;
import android.graphics.Bitmap;
import android.os.Build;
import android.provider.MediaStore;
import android.util.LruCache;
import android.util.Size;
import android.widget.ImageView;

import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/** Loads small thumbnails off the UI thread, with an in-memory LRU cache. */
final class ThumbLoader {

    private static final ExecutorService POOL = Executors.newFixedThreadPool(3);
    private static final LruCache<String, Bitmap> CACHE = new LruCache<String, Bitmap>(
            (int) (Runtime.getRuntime().maxMemory() / 8 / 1024)) {
        @Override
        protected int sizeOf(String key, Bitmap value) {
            return value.getByteCount() / 1024;
        }
    };

    private ThumbLoader() {
    }

    static void load(Context ctx, MediaItem item, ImageView view) {
        final String key = item.key();
        view.setTag(key);
        Bitmap cached = CACHE.get(key);
        if (cached != null) {
            view.setImageBitmap(cached);
            return;
        }
        view.setImageResource(item.isVideo
                ? android.R.drawable.ic_media_play
                : android.R.drawable.ic_menu_gallery);
        Context app = ctx.getApplicationContext();
        POOL.execute(() -> {
            Bitmap bmp = decode(app, item);
            if (bmp != null) {
                CACHE.put(key, bmp);
            }
            view.post(() -> {
                if (bmp != null && key.equals(view.getTag())) {
                    view.setImageBitmap(bmp);
                }
            });
        });
    }

    private static Bitmap decode(Context ctx, MediaItem item) {
        ContentResolver cr = ctx.getContentResolver();
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                return cr.loadThumbnail(item.uri, new Size(320, 320), null);
            }
            return item.isVideo
                    ? MediaStore.Video.Thumbnails.getThumbnail(cr, item.id, MediaStore.Video.Thumbnails.MINI_KIND, null)
                    : MediaStore.Images.Thumbnails.getThumbnail(cr, item.id, MediaStore.Images.Thumbnails.MINI_KIND, null);
        } catch (Exception e) {
            return null;
        }
    }
}
