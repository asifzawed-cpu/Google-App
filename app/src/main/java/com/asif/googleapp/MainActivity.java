package com.asif.googleapp;

import android.Manifest;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.os.Build;
import android.os.Bundle;
import android.view.Menu;
import android.view.MenuItem;
import android.view.View;
import android.widget.EditText;
import android.widget.Toast;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.TextView;

import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.appcompat.app.AlertDialog;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.content.ContextCompat;
import androidx.recyclerview.widget.GridLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import com.google.android.material.bottomnavigation.BottomNavigationView;

import java.util.List;

/** Gallery home: Pictures / Videos / All tabs, each listing folders (subfolders included). */
public class MainActivity extends AppCompatActivity {

    private int mode = GalleryData.MODE_PICTURES;
    private FolderAdapter adapter;
    private RecyclerView recycler;
    private LinearLayout emptyView;
    private TextView emptyText;
    private Button btnGrant;

    private final ActivityResultLauncher<String[]> permissionLauncher =
            registerForActivityResult(new ActivityResultContracts.RequestMultiplePermissions(),
                    result -> loadMedia());

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_main);

        recycler = findViewById(R.id.recycler);
        emptyView = findViewById(R.id.emptyView);
        emptyText = findViewById(R.id.emptyText);
        btnGrant = findViewById(R.id.btnGrant);

        adapter = new FolderAdapter(this::openFolder);
        recycler.setLayoutManager(new GridLayoutManager(this, 2));
        recycler.setAdapter(adapter);

        BottomNavigationView nav = findViewById(R.id.bottomNav);
        nav.setOnItemSelectedListener(item -> {
            int id = item.getItemId();
            if (id == R.id.nav_videos) {
                mode = GalleryData.MODE_VIDEOS;
            } else if (id == R.id.nav_all) {
                mode = GalleryData.MODE_ALL;
            } else {
                mode = GalleryData.MODE_PICTURES;
            }
            showFolders();
            return true;
        });

        btnGrant.setOnClickListener(v -> permissionLauncher.launch(requiredPermissions()));

        if (hasMediaPermission()) {
            loadMedia();
        } else {
            permissionLauncher.launch(requiredPermissions());
        }
    }

    @Override
    protected void onResume() {
        super.onResume();
        if (GalleryData.isLoaded()) {
            showFolders();
        }
    }

    private String[] requiredPermissions() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            return new String[]{Manifest.permission.READ_MEDIA_IMAGES, Manifest.permission.READ_MEDIA_VIDEO};
        }
        return new String[]{Manifest.permission.READ_EXTERNAL_STORAGE};
    }

    private boolean hasMediaPermission() {
        for (String p : requiredPermissions()) {
            if (ContextCompat.checkSelfPermission(this, p) != PackageManager.PERMISSION_GRANTED) {
                return false;
            }
        }
        return true;
    }

    private void loadMedia() {
        if (!hasMediaPermission()) {
            showFolders();
            return;
        }
        new Thread(() -> {
            try {
                GalleryData.scan(getApplicationContext());
            } catch (Exception e) {
                // Leave the index as it was; the empty state explains what to do.
            }
            runOnUiThread(this::showFolders);
        }).start();
    }

    private void showFolders() {
        List<GalleryData.Folder> folders = GalleryData.folders(mode);
        adapter.submit(folders);

        boolean granted = hasMediaPermission();
        boolean empty = folders.isEmpty();
        recycler.setVisibility(empty ? View.GONE : View.VISIBLE);
        emptyView.setVisibility(empty ? View.VISIBLE : View.GONE);
        btnGrant.setVisibility(granted ? View.GONE : View.VISIBLE);

        if (!granted) {
            emptyText.setText(R.string.need_permission);
        } else if (!GalleryData.isLoaded()) {
            emptyText.setText(R.string.loading_media);
        } else {
            emptyText.setText(R.string.empty_media);
        }

        if (getSupportActionBar() != null) {
            getSupportActionBar().setSubtitle(folders.size() + " folders");
        }
    }

    private void openFolder(GalleryData.Folder folder) {
        Intent i = new Intent(this, FolderActivity.class);
        i.putExtra(FolderActivity.EXTRA_PATH, folder.path);
        i.putExtra(FolderActivity.EXTRA_NAME, folder.name);
        i.putExtra(FolderActivity.EXTRA_MODE, mode);
        startActivity(i);
    }

    @Override
    public boolean onCreateOptionsMenu(Menu menu) {
        getMenuInflater().inflate(R.menu.main_menu, menu);
        return true;
    }

    @Override
    public boolean onOptionsItemSelected(MenuItem item) {
        int id = item.getItemId();
        if (id == R.id.action_refresh) {
            loadMedia();
            return true;
        }
        if (id == R.id.action_creator) {
            startActivity(new Intent(this, CreatorActivity.class));
            return true;
        }
        if (id == R.id.action_stage) {
            showStageChooser();
            return true;
        }
        if (id == R.id.action_summarizer) {
            startActivity(new Intent(this, SummarizerActivity.class));
            return true;
        }
        return super.onOptionsItemSelected(item);
    }

    private void showStageChooser() {
        String[] modes = {
                getString(R.string.stage_mode_all),
                getString(R.string.stage_mode_folder),
                getString(R.string.stage_mode_similar)
        };
        new AlertDialog.Builder(this)
                .setTitle(R.string.stage_view)
                .setItems(modes, (d, which) -> {
                    if (which == 0) {
                        startStage(StageActivity.MODE_ALL, null, null);
                    } else if (which == 1) {
                        pickFolderForStage();
                    } else {
                        askSearchForStage();
                    }
                })
                .show();
    }

    private void pickFolderForStage() {
        List<GalleryData.Folder> folders = GalleryData.folders(GalleryData.MODE_PICTURES);
        if (folders.isEmpty()) {
            Toast.makeText(this, R.string.stage_empty, Toast.LENGTH_SHORT).show();
            return;
        }
        String[] names = new String[folders.size()];
        for (int i = 0; i < folders.size(); i++) {
            GalleryData.Folder f = folders.get(i);
            names[i] = f.name + "  (" + f.countsText() + ")";
        }
        new AlertDialog.Builder(this)
                .setTitle(R.string.stage_pick_folder)
                .setItems(names, (d, which) ->
                        startStage(StageActivity.MODE_FOLDER, folders.get(which).path, null))
                .show();
    }

    private void askSearchForStage() {
        EditText input = new EditText(this);
        input.setHint(R.string.stage_search_hint);
        new AlertDialog.Builder(this)
                .setTitle(R.string.stage_search_title)
                .setView(input)
                .setPositiveButton(R.string.stage_play, (d, w) ->
                        startStage(StageActivity.MODE_SIMILAR, null, input.getText().toString().trim()))
                .setNegativeButton(android.R.string.cancel, null)
                .show();
    }

    private void startStage(int mode, String folder, String query) {
        Intent i = new Intent(this, StageActivity.class);
        i.putExtra(StageActivity.EXTRA_MODE, mode);
        i.putExtra(StageActivity.EXTRA_FOLDER, folder);
        i.putExtra(StageActivity.EXTRA_QUERY, query);
        startActivity(i);
    }
}
