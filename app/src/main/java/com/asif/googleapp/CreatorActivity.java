package com.asif.googleapp;

import android.content.ContentValues;
import android.content.Intent;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.media.MediaMetadataRetriever;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.provider.MediaStore;
import android.text.Layout;
import android.text.StaticLayout;
import android.text.TextPaint;
import android.view.View;
import android.widget.Button;
import android.widget.EditText;
import android.widget.ProgressBar;
import android.widget.RadioGroup;
import android.widget.TextView;
import android.widget.Toast;

import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.appcompat.app.AppCompatActivity;

import com.google.common.collect.ImmutableList;

import androidx.media3.common.Effect;
import androidx.media3.common.MediaItem;
import androidx.media3.common.audio.AudioProcessor;
import androidx.media3.effect.BitmapOverlay;
import androidx.media3.effect.OverlayEffect;
import androidx.media3.effect.Presentation;
import androidx.media3.effect.TextureOverlay;
import androidx.media3.transformer.Composition;
import androidx.media3.transformer.EditedMediaItem;
import androidx.media3.transformer.EditedMediaItemSequence;
import androidx.media3.transformer.Effects;
import androidx.media3.transformer.ExportException;
import androidx.media3.transformer.ExportResult;
import androidx.media3.transformer.ProgressHolder;
import androidx.media3.transformer.Transformer;

import java.io.File;
import java.io.FileInputStream;
import java.io.InputStream;
import java.io.OutputStream;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * Builds a short video from picked photos and clips, with optional music and a caption,
 * exports it with Media3 Transformer into Movies/GallerySmart, and offers a Share button.
 */
public class CreatorActivity extends AppCompatActivity {

    private static final long IMAGE_MS = 3000;

    private final List<Uri> picks = new ArrayList<>();
    private Uri music;
    private int outW = 720;
    private int outH = 1280;

    private Transformer transformer;
    private File outFile;
    private Uri exported;
    private final ProgressHolder holder = new ProgressHolder();
    private final Handler main = new Handler(Looper.getMainLooper());
    private final ExecutorService io = Executors.newSingleThreadExecutor();

    private TextView picksText;
    private TextView musicText;
    private TextView status;
    private EditText caption;
    private RadioGroup presets;
    private Button btnExport;
    private Button btnShare;
    private ProgressBar progress;

    private final ActivityResultLauncher<String[]> pickMedia =
            registerForActivityResult(new ActivityResultContracts.OpenMultipleDocuments(), uris -> {
                picks.clear();
                if (uris != null) {
                    picks.addAll(uris);
                }
                picksText.setText(picks.isEmpty()
                        ? getString(R.string.creator_none)
                        : getString(R.string.creator_picked, picks.size()));
            });

    private final ActivityResultLauncher<String[]> pickMusic =
            registerForActivityResult(new ActivityResultContracts.OpenDocument(), uri -> {
                music = uri;
                musicText.setText(uri == null
                        ? getString(R.string.creator_music_none)
                        : getString(R.string.creator_music_set));
            });

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_creator);
        setTitle(R.string.creator_title);
        if (getSupportActionBar() != null) {
            getSupportActionBar().setDisplayHomeAsUpEnabled(true);
        }

        picksText = findViewById(R.id.picksText);
        musicText = findViewById(R.id.musicText);
        status = findViewById(R.id.status);
        caption = findViewById(R.id.caption);
        presets = findViewById(R.id.presets);
        btnExport = findViewById(R.id.btnExport);
        btnShare = findViewById(R.id.btnShare);
        progress = findViewById(R.id.progress);

        findViewById(R.id.btnPick).setOnClickListener(v ->
                pickMedia.launch(new String[]{"image/*", "video/*"}));
        findViewById(R.id.btnMusic).setOnClickListener(v ->
                pickMusic.launch(new String[]{"audio/*"}));

        presets.setOnCheckedChangeListener((group, id) -> {
            if (id == R.id.preset169) {
                outW = 1280;
                outH = 720;
            } else if (id == R.id.preset11) {
                outW = 1080;
                outH = 1080;
            } else {
                outW = 720;
                outH = 1280;
            }
        });

        btnExport.setOnClickListener(v -> startExportFlow());
        btnShare.setOnClickListener(v -> shareExported());
    }

    @Override
    public boolean onOptionsItemSelected(android.view.MenuItem item) {
        if (item.getItemId() == android.R.id.home) {
            finish();
            return true;
        }
        return super.onOptionsItemSelected(item);
    }

    private void setBusy(boolean busy) {
        btnExport.setEnabled(!busy);
        progress.setVisibility(busy ? View.VISIBLE : View.GONE);
        progress.setProgress(0);
    }

    private void startExportFlow() {
        if (picks.isEmpty()) {
            Toast.makeText(this, R.string.creator_empty, Toast.LENGTH_SHORT).show();
            return;
        }
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) {
            Toast.makeText(this, R.string.creator_android10, Toast.LENGTH_LONG).show();
            return;
        }
        setBusy(true);
        btnShare.setVisibility(View.GONE);
        status.setText(R.string.creator_preparing);
        io.execute(() -> {
            long total = computeTotalMs();
            main.post(() -> buildAndExport(total));
        });
    }

    /** Length of the stitched video: videos use their real length, photos get IMAGE_MS each. */
    private long computeTotalMs() {
        long total = 0;
        for (Uri u : picks) {
            total += isVideo(u) ? videoMs(u) : IMAGE_MS;
        }
        return total;
    }

    private boolean isVideo(Uri u) {
        String type = getContentResolver().getType(u);
        return type != null && type.startsWith("video");
    }

    private long videoMs(Uri u) {
        MediaMetadataRetriever r = new MediaMetadataRetriever();
        try {
            r.setDataSource(this, u);
            String d = r.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION);
            return d == null ? IMAGE_MS : Long.parseLong(d);
        } catch (Exception e) {
            return IMAGE_MS;
        } finally {
            try {
                r.release();
            } catch (Exception ignored) {
                // nothing to clean up
            }
        }
    }

    private void buildAndExport(long totalMs) {
        try {
            Presentation fit = Presentation.createForWidthAndHeight(
                    outW, outH, Presentation.LAYOUT_SCALE_TO_FIT_WITH_CROP);
            List<Effect> videoEffects = new ArrayList<>();
            videoEffects.add(fit);

            String text = caption.getText().toString().trim();
            if (!text.isEmpty()) {
                BitmapOverlay overlay = BitmapOverlay.createStaticBitmapOverlay(captionBitmap(text));
                videoEffects.add(new OverlayEffect(ImmutableList.<TextureOverlay>of(overlay)));
            }
            Effects effects = new Effects(ImmutableList.<AudioProcessor>of(), videoEffects);

            List<EditedMediaItem> items = new ArrayList<>();
            for (Uri u : picks) {
                MediaItem mi = isVideo(u)
                        ? MediaItem.fromUri(u)
                        : new MediaItem.Builder().setUri(u).setImageDurationMs(IMAGE_MS).build();
                items.add(new EditedMediaItem.Builder(mi).setEffects(effects).build());
            }
            EditedMediaItemSequence videoSeq = new EditedMediaItemSequence(items);

            Composition composition;
            if (music != null) {
                // Music is clipped to the video length so it never runs past the last frame.
                MediaItem am = new MediaItem.Builder()
                        .setUri(music)
                        .setClippingConfiguration(new MediaItem.ClippingConfiguration.Builder()
                                .setEndPositionMs(totalMs).build())
                        .build();
                EditedMediaItemSequence audioSeq = new EditedMediaItemSequence(
                        java.util.Collections.singletonList(
                                new EditedMediaItem.Builder(am).setRemoveVideo(true).build()));
                composition = new Composition.Builder(
                        ImmutableList.<EditedMediaItemSequence>of(videoSeq, audioSeq)).build();
            } else {
                composition = new Composition.Builder(
                        ImmutableList.<EditedMediaItemSequence>of(videoSeq)).build();
            }

            outFile = new File(getCacheDir(), "creator_" + System.currentTimeMillis() + ".mp4");
            transformer = new Transformer.Builder(this)
                    .addListener(new Transformer.Listener() {
                        @Override
                        public void onCompleted(Composition c, ExportResult result) {
                            main.removeCallbacks(CreatorActivity.this::pollProgress);
                            saveToGallery(outFile);
                        }

                        @Override
                        public void onError(Composition c, ExportResult result, ExportException e) {
                            main.removeCallbacks(CreatorActivity.this::pollProgress);
                            setBusy(false);
                            status.setText(getString(R.string.creator_failed, e.getMessage()));
                        }
                    })
                    .build();
            transformer.start(composition, outFile.getAbsolutePath());
            status.setText(R.string.creator_exporting);
            pollProgress();
        } catch (Exception e) {
            setBusy(false);
            status.setText(getString(R.string.creator_failed, e.getMessage()));
        }
    }

    private void pollProgress() {
        if (transformer == null) {
            return;
        }
        transformer.getProgress(holder);
        progress.setProgress(holder.progress);
        main.postDelayed(this::pollProgress, 500);
    }

    /** Transparent frame-sized bitmap with the caption along the bottom, used as a static overlay. */
    private Bitmap captionBitmap(String text) {
        Bitmap b = Bitmap.createBitmap(outW, outH, Bitmap.Config.ARGB_8888);
        Canvas c = new Canvas(b);
        TextPaint p = new TextPaint(Paint.ANTI_ALIAS_FLAG);
        p.setColor(Color.WHITE);
        p.setTextSize(outH * 0.045f);
        p.setShadowLayer(outH * 0.006f, 0, 0, Color.BLACK);
        int textW = (int) (outW * 0.86f);
        StaticLayout layout = StaticLayout.Builder
                .obtain(text, 0, text.length(), p, textW)
                .setAlignment(Layout.Alignment.ALIGN_CENTER)
                .build();
        c.translate((outW - textW) / 2f, outH - layout.getHeight() - outH * 0.08f);
        layout.draw(c);
        return b;
    }

    /** Copies the finished file into the public Movies/GallerySmart folder via MediaStore. */
    private void saveToGallery(File file) {
        io.execute(() -> {
            try {
                String name = "GallerySmart_" + System.currentTimeMillis() + ".mp4";
                ContentValues v = new ContentValues();
                v.put(MediaStore.Video.Media.DISPLAY_NAME, name);
                v.put(MediaStore.Video.Media.MIME_TYPE, "video/mp4");
                v.put(MediaStore.MediaColumns.RELATIVE_PATH, "Movies/GallerySmart");
                v.put(MediaStore.MediaColumns.IS_PENDING, 1);
                Uri dest = getContentResolver().insert(MediaStore.Video.Media.EXTERNAL_CONTENT_URI, v);
                if (dest == null) {
                    throw new IllegalStateException("MediaStore insert failed");
                }
                try (InputStream in = new FileInputStream(file);
                     OutputStream out = getContentResolver().openOutputStream(dest)) {
                    byte[] buf = new byte[64 * 1024];
                    int n;
                    while (out != null && (n = in.read(buf)) > 0) {
                        out.write(buf, 0, n);
                    }
                }
                ContentValues done = new ContentValues();
                done.put(MediaStore.MediaColumns.IS_PENDING, 0);
                getContentResolver().update(dest, done, null, null);
                file.delete();
                exported = dest;
                main.post(() -> {
                    setBusy(false);
                    status.setText(R.string.creator_saved);
                    btnShare.setVisibility(View.VISIBLE);
                });
            } catch (Exception e) {
                main.post(() -> {
                    setBusy(false);
                    status.setText(getString(R.string.creator_failed, e.getMessage()));
                });
            }
        });
    }

    private void shareExported() {
        if (exported == null) {
            return;
        }
        Intent s = new Intent(Intent.ACTION_SEND);
        s.setType("video/mp4");
        s.putExtra(Intent.EXTRA_STREAM, exported);
        s.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
        startActivity(Intent.createChooser(s, getString(R.string.creator_share)));
    }

    @Override
    protected void onDestroy() {
        main.removeCallbacksAndMessages(null);
        if (transformer != null) {
            transformer.cancel();
        }
        io.shutdownNow();
        super.onDestroy();
    }
}
