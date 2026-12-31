package com.asif.googleapp;

import android.app.PendingIntent;
import android.content.ActivityNotFoundException;
import android.content.Intent;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.provider.MediaStore;
import android.view.Menu;
import android.view.MenuItem;
import android.view.View;
import android.widget.Toast;

import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.IntentSenderRequest;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.appcompat.app.AlertDialog;
import androidx.appcompat.app.AppCompatActivity;
import androidx.recyclerview.widget.GridLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import java.util.ArrayList;
import java.util.List;

/** One folder's photos and videos. Long-press to select, then delete (with system confirmation). */
public class FolderActivity extends AppCompatActivity implements MediaAdapter.Listener {

    static final String EXTRA_PATH = "path";
    static final String EXTRA_NAME = "name";
    static final String EXTRA_MODE = "mode";

    private MediaAdapter adapter;
    private String folderName = "";
    private List<MediaItem> pendingDelete;

    private final ActivityResultLauncher<IntentSenderRequest> deleteLauncher =
            registerForActivityResult(new ActivityResultContracts.StartIntentSenderForResult(), result -> {
                if (result.getResultCode() == RESULT_OK && pendingDelete != null) {
                    onRemoved(pendingDelete);
                }
                pendingDelete = null;
            });

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_folder);

        String path = getIntent().getStringExtra(EXTRA_PATH);
        folderName = getIntent().getStringExtra(EXTRA_NAME);
        if (folderName == null) {
            folderName = "";
        }
        int mode = getIntent().getIntExtra(EXTRA_MODE, GalleryData.MODE_ALL);

        if (getSupportActionBar() != null) {
            getSupportActionBar().setDisplayHomeAsUpEnabled(true);
        }

        RecyclerView recycler = findViewById(R.id.recycler);
        recycler.setLayoutManager(new GridLayoutManager(this, 3));
        adapter = new MediaAdapter(this, this);
        recycler.setAdapter(adapter);
        adapter.submit(GalleryData.inFolder(path == null ? "" : path, mode));

        findViewById(R.id.emptyView).setVisibility(adapter.getItemCount() == 0 ? View.VISIBLE : View.GONE);
    }

    @Override
    public void onOpen(MediaItem item) {
        if (item.isVideo) {
            Intent v = new Intent(this, VideoPlayerActivity.class);
            v.putExtra(VideoPlayerActivity.EXTRA_URI, item.uri.toString());
            v.putExtra(VideoPlayerActivity.EXTRA_NAME, item.name);
            startActivity(v);
            return;
        }
        Intent i = new Intent(Intent.ACTION_VIEW);
        i.setDataAndType(item.uri, item.isVideo ? "video/*" : "image/*");
        i.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
        try {
            startActivity(i);
        } catch (ActivityNotFoundException e) {
            Toast.makeText(this, R.string.no_viewer, Toast.LENGTH_SHORT).show();
        }
    }

    @Override
    public void onSelectionChanged(int count) {
        setTitle(count > 0 ? getString(R.string.selected_count, count) : folderName);
        invalidateOptionsMenu();
    }

    @Override
    public boolean onCreateOptionsMenu(Menu menu) {
        getMenuInflater().inflate(R.menu.folder_menu, menu);
        return true;
    }

    @Override
    public boolean onPrepareOptionsMenu(Menu menu) {
        menu.findItem(R.id.action_delete).setVisible(adapter.selectedCount() > 0);
        return super.onPrepareOptionsMenu(menu);
    }

    @Override
    public boolean onOptionsItemSelected(MenuItem item) {
        int id = item.getItemId();
        if (id == android.R.id.home) {
            finish();
            return true;
        }
        if (id == R.id.action_select_all) {
            adapter.selectAll();
            return true;
        }
        if (id == R.id.action_delete) {
            confirmDelete();
            return true;
        }
        return super.onOptionsItemSelected(item);
    }

    @Override
    public void onBackPressed() {
        if (adapter.selectedCount() > 0) {
            adapter.clearSelection();
            return;
        }
        super.onBackPressed();
    }

    private void confirmDelete() {
        List<MediaItem> sel = adapter.selectedItems();
        if (sel.isEmpty()) {
            return;
        }
        new AlertDialog.Builder(this)
                .setTitle(R.string.delete_title)
                .setMessage(getString(R.string.delete_message, sel.size()))
                .setPositiveButton(R.string.btn_delete, (d, w) -> performDelete(sel))
                .setNegativeButton(android.R.string.cancel, null)
                .show();
    }

    private void performDelete(List<MediaItem> sel) {
        List<Uri> uris = new ArrayList<>();
        for (MediaItem m : sel) {
            uris.add(m.uri);
        }

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            // Android 11+: the system shows its own confirmation and performs the delete.
            try {
                PendingIntent pi = MediaStore.createDeleteRequest(getContentResolver(), uris);
                pendingDelete = sel;
                deleteLauncher.launch(new IntentSenderRequest.Builder(pi.getIntentSender()).build());
            } catch (Exception e) {
                pendingDelete = null;
                Toast.makeText(this, R.string.delete_failed, Toast.LENGTH_SHORT).show();
            }
            return;
        }

        // Android 10 and older: delete directly; the system refuses files we do not own.
        List<MediaItem> removed = new ArrayList<>();
        for (MediaItem m : sel) {
            try {
                if (getContentResolver().delete(m.uri, null, null) > 0) {
                    removed.add(m);
                }
            } catch (Exception ignored) {
                // Not allowed for this file; it stays in the folder.
            }
        }
        onRemoved(removed);
        if (removed.size() < sel.size()) {
            Toast.makeText(this, R.string.delete_failed, Toast.LENGTH_SHORT).show();
        }
    }

    private void onRemoved(List<MediaItem> gone) {
        GalleryData.remove(gone);
        adapter.remove(gone);
        findViewById(R.id.emptyView).setVisibility(adapter.getItemCount() == 0 ? View.VISIBLE : View.GONE);
        if (!gone.isEmpty()) {
            Toast.makeText(this, getString(R.string.deleted_count, gone.size()), Toast.LENGTH_SHORT).show();
        }
    }
}
