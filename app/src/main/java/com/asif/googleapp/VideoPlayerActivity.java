package com.asif.googleapp;

import android.content.Intent;
import android.net.Uri;
import android.os.Bundle;

import androidx.appcompat.app.AppCompatActivity;
import androidx.media3.common.MediaItem;
import androidx.media3.exoplayer.ExoPlayer;
import androidx.media3.ui.PlayerView;

/** Plays one video in-app with Media3 ExoPlayer and its standard controls. */
public class VideoPlayerActivity extends AppCompatActivity {

    static final String EXTRA_URI = "uri";
    static final String EXTRA_NAME = "name";

    private ExoPlayer player;
    private PlayerView playerView;
    private long resumeAt = 0;
    private boolean resumePlay = true;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_player);
        playerView = findViewById(R.id.playerView);

        Intent intent = getIntent();
        String name = intent.getStringExtra(EXTRA_NAME);
        if (getSupportActionBar() != null) {
            getSupportActionBar().setDisplayHomeAsUpEnabled(true);
        }
        setTitle(name == null ? "" : name);

        String raw = intent.getStringExtra(EXTRA_URI);
        if (raw == null) {
            finish();
            return;
        }
        Uri uri = Uri.parse(raw);
        if (savedInstanceState != null) {
            resumeAt = savedInstanceState.getLong("pos", 0);
            resumePlay = savedInstanceState.getBoolean("play", true);
        }
        player = new ExoPlayer.Builder(this).build();
        playerView.setPlayer(player);
        player.setMediaItem(MediaItem.fromUri(uri));
        player.seekTo(resumeAt);
        player.setPlayWhenReady(resumePlay);
        player.prepare();
    }

    @Override
    public boolean onOptionsItemSelected(android.view.MenuItem item) {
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
