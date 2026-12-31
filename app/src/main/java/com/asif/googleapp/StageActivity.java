package com.asif.googleapp;

import android.content.Intent;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.view.GestureDetector;
import android.view.MotionEvent;
import android.view.WindowManager;
import android.view.animation.LinearInterpolator;
import android.widget.ImageView;
import android.widget.TextView;
import android.widget.Toast;

import androidx.appcompat.app.AppCompatActivity;

import java.io.InputStream;
import java.text.DateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;
import java.util.Set;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * Full-screen photo slideshow with a slow zoom/pan (Ken Burns) on each photo.
 * Tap the left or right third to go back or forward; tap the middle to pause.
 */
public class StageActivity extends AppCompatActivity {

    static final String EXTRA_MODE = "mode";
    static final String EXTRA_FOLDER = "folder";
    static final String EXTRA_QUERY = "query";

    static final int MODE_ALL = 0;
    static final int MODE_FOLDER = 1;
    static final int MODE_SIMILAR = 2;

    private static final long HOLD_MS = 4500;

    private final List<MediaItem> playlist = new ArrayList<>();
    private final Handler handler = new Handler(Looper.getMainLooper());
    private final ExecutorService io = Executors.newSingleThreadExecutor();
    private final Runnable advance = () -> move(1);

    private ImageView stage;
    private TextView caption;
    private GestureDetector gestures;
    private int index = 0;
    private int token = 0;
    private int screenW;
    private int screenH;
    private boolean paused = false;
    private boolean visible = false;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_stage);
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        if (getSupportActionBar() != null) {
            getSupportActionBar().hide();
        }

        stage = findViewById(R.id.stage);
        caption = findViewById(R.id.caption);
        screenW = getResources().getDisplayMetrics().widthPixels;
        screenH = getResources().getDisplayMetrics().heightPixels;

        buildPlaylist(getIntent());
        if (playlist.isEmpty()) {
            Toast.makeText(this, R.string.stage_empty, Toast.LENGTH_SHORT).show();
            finish();
            return;
        }

        gestures = new GestureDetector(this, new GestureDetector.SimpleOnGestureListener() {
            @Override
            public boolean onDown(MotionEvent e) {
                return true;
            }

            @Override
            public boolean onSingleTapConfirmed(MotionEvent e) {
                onTap(e.getX());
                return true;
            }
        });
        stage.setOnTouchListener((v, e) -> {
            gestures.onTouchEvent(e);
            return true;
        });

        show(0);
    }

    private void buildPlaylist(Intent intent) {
        int mode = intent.getIntExtra(EXTRA_MODE, MODE_ALL);
        List<MediaItem> src;
        if (mode == MODE_FOLDER) {
            String folder = intent.getStringExtra(EXTRA_FOLDER);
            src = GalleryData.inFolder(folder == null ? "" : folder, GalleryData.MODE_PICTURES);
        } else if (mode == MODE_SIMILAR) {
            Set<String> keys = MediaDb.get(this).similarTo(intent.getStringExtra(EXTRA_QUERY));
            src = GalleryData.photosWithKeys(keys);
        } else {
            src = GalleryData.allPhotos();
        }
        playlist.addAll(src);
    }

    private void onTap(float x) {
        if (x < screenW / 3f) {
            move(-1);
        } else if (x > screenW * 2 / 3f) {
            move(1);
        } else {
            paused = !paused;
            if (paused) {
                handler.removeCallbacks(advance);
            } else {
                scheduleAdvance();
            }
        }
    }

    private void move(int delta) {
        if (playlist.isEmpty()) {
            return;
        }
        int n = playlist.size();
        index = ((index + delta) % n + n) % n;
        show(index);
    }

    private void scheduleAdvance() {
        handler.removeCallbacks(advance);
        if (!paused && visible && !playlist.isEmpty()) {
            handler.postDelayed(advance, HOLD_MS);
        }
    }

    private void show(int i) {
        final int t = ++token;
        final MediaItem m = playlist.get(i);
        caption.setText(m.name + "  ·  " + (i + 1) + " / " + playlist.size() + "  ·  "
                + DateFormat.getDateInstance().format(new Date(m.dateAdded * 1000L)));
        scheduleAdvance();
        io.execute(() -> {
            Bitmap bmp = decode(m);
            runOnUiThread(() -> {
                if (t != token || isFinishing()) {
                    return;
                }
                if (bmp == null) {
                    handler.post(advance); // unreadable file: skip it
                    return;
                }
                animateIn(bmp, i);
            });
        });
    }

    /** Fade to the new photo, then drift and zoom slowly across it. */
    private void animateIn(Bitmap bmp, int i) {
        stage.animate().cancel();
        stage.animate().alpha(0f).setDuration(250).withEndAction(() -> {
            stage.setImageBitmap(bmp);
            boolean zoomIn = (i % 2 == 0);
            float from = zoomIn ? 1.0f : 1.12f;
            float to = zoomIn ? 1.12f : 1.0f;
            float pan = (i % 4 < 2 ? 1 : -1) * screenW * 0.03f;
            stage.setScaleX(from);
            stage.setScaleY(from);
            stage.setTranslationX(-pan);
            stage.setTranslationY(0f);
            stage.animate().alpha(1f).setDuration(350).start();
            stage.animate().scaleX(to).scaleY(to).translationX(pan)
                    .setDuration(HOLD_MS + 500)
                    .setInterpolator(new LinearInterpolator())
                    .start();
        }).start();
    }

    /** Decodes a photo downsampled to roughly screen size, so large camera files stay light. */
    private Bitmap decode(MediaItem m) {
        try {
            BitmapFactory.Options o = new BitmapFactory.Options();
            o.inJustDecodeBounds = true;
            try (InputStream in = getContentResolver().openInputStream(m.uri)) {
                BitmapFactory.decodeStream(in, null, o);
            }
            int sample = 1;
            while (o.outWidth / (sample * 2) >= screenW && o.outHeight / (sample * 2) >= screenH) {
                sample *= 2;
            }
            o.inJustDecodeBounds = false;
            o.inSampleSize = sample;
            try (InputStream in = getContentResolver().openInputStream(m.uri)) {
                return BitmapFactory.decodeStream(in, null, o);
            }
        } catch (Exception e) {
            return null;
        }
    }

    @Override
    protected void onResume() {
        super.onResume();
        visible = true;
        scheduleAdvance();
    }

    @Override
    protected void onPause() {
        visible = false;
        handler.removeCallbacks(advance);
        super.onPause();
    }

    @Override
    protected void onDestroy() {
        handler.removeCallbacksAndMessages(null);
        io.shutdownNow();
        super.onDestroy();
    }
}
