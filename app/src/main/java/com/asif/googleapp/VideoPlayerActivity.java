package com.asif.googleapp;

import android.content.Intent;
import android.net.Uri;
import android.os.Bundle;
import android.view.MenuItem;
import android.view.View;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import androidx.appcompat.app.AppCompatActivity;
import androidx.media3.common.MediaItem;
import androidx.media3.common.PlaybackException;
import androidx.media3.common.Player;
import androidx.media3.exoplayer.DefaultLoadControl;
import androidx.media3.exoplayer.DefaultRenderersFactory;
import androidx.media3.exoplayer.ExoPlayer;
import androidx.media3.exoplayer.SeekParameters;
import androidx.media3.ui.PlayerView;

/**
 * Plays one video in-app with Media3 ExoPlayer and its standard controls.
 * On a playback error it shows the reason, with Retry and "Open in another app".
 */
public class VideoPlayerActivity extends AppCompatActivity {

    static final String EXTRA_URI = "uri";
    static final String EXTRA_NAME = "name";

    private ExoPlayer player;
    private PlayerView playerView;
    private LinearLayout errorBox;
    private TextView errorText;
    private Button btnRetry;
    private Button btnExternal;
    private Uri uri;
    private long resumeAt = 0;
    private boolean resumePlay = true;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_player);
        playerView = findViewById(R.id.playerView);
        errorBox = findViewById(R.id.errorBox);
        errorText = findViewById(R.id.errorText);
        btnRetry = findViewById(R.id.btnRetry);
        btnExternal = findViewById(R.id.btnExternal);

        if (getSupportActionBar() != null) {
            getSupportActionBar().setDisplayHomeAsUpEnabled(true);
        }
        String name = getIntent().getStringExtra(EXTRA_NAME);
        setTitle(name == null ? "" : name);

        String raw = getIntent().getStringExtra(EXTRA_URI);
        if (raw == null) {
            finish();
            return;
        }
        uri = Uri.parse(raw);
        if (savedInstanceState != null) {
            resumeAt = savedInstanceState.getLong("pos", 0);
            resumePlay = savedInstanceState.getBoolean("play", true);
        }

        // Fall back to another decoder if the first one fails; tolerant seeking so skips land.
        DefaultRenderersFactory renderers = new DefaultRenderersFactory(this)
                .setEnableDecoderFallback(true);
        player = new ExoPlayer.Builder(this)
                .setRenderersFactory(renderers)
                .setSeekParameters(SeekParameters.CLOSEST_SYNC)
                .setLoadControl(new DefaultLoadControl.Builder()
                        .setBufferDurationsMs(15000, 50000, 1000, 2000)
                        .build())
                .build();
        player.addListener(new Player.Listener() {
            @Override
            public void onPlayerError(PlaybackException error) {
                showError(error);
            }

            @Override
            public void onPlaybackStateChanged(int state) {
                if (state == Player.STATE_READY) {
                    hideError();
                }
            }
        });
        playerView.setPlayer(player);

        btnRetry.setOnClickListener(v -> {
            hideError();
            load(player.getCurrentPosition(), true);
        });
        btnExternal.setOnClickListener(v -> openExternal());

        load(resumeAt, resumePlay);
    }

    private void load(long positionMs, boolean play) {
        player.setMediaItem(MediaItem.fromUri(uri));
        player.seekTo(positionMs);
        player.setPlayWhenReady(play);
        player.prepare();
    }

    private void showError(PlaybackException error) {
        resumeAt = player.getCurrentPosition();
        errorText.setText(getString(R.string.player_error, error.getErrorCodeName()));
        errorBox.setVisibility(View.VISIBLE);
    }

    private void hideError() {
        errorBox.setVisibility(View.GONE);
    }

    private void openExternal() {
        Intent i = new Intent(Intent.ACTION_VIEW);
        i.setDataAndType(uri, "video/*");
        i.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
        try {
            startActivity(i);
        } catch (Exception e) {
            Toast.makeText(this, R.string.no_viewer, Toast.LENGTH_SHORT).show();
        }
    }

    @Override
    public boolean onOptionsItemSelected(MenuItem item) {
        if (item.getItemId() == android.R.id.home) {
            finish();
            return true;
        }
        return super.onOptionsItemSelected(item);
    }

    @Override
    protected void onSaveInstanceState(Bundle outState) {
        super.onSaveInstanceState(outState);
        if (player != null) {
            outState.putLong("pos", player.getCurrentPosition());
            outState.putBoolean("play", player.getPlayWhenReady());
        }
    }

    @Override
    protected void onStop() {
        super.onStop();
        if (player != null) {
            player.pause();
        }
    }

    @Override
    protected void onDestroy() {
        if (player != null) {
            player.release();
            player = null;
        }
        super.onDestroy();
    }
}
