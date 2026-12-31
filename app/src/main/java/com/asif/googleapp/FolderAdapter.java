package com.asif.googleapp;

import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ImageView;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.recyclerview.widget.RecyclerView;

import java.util.ArrayList;
import java.util.List;

/** Grid of folder tiles: cover thumbnail, name and photo/video counts. */
final class FolderAdapter extends RecyclerView.Adapter<FolderAdapter.VH> {

    interface OnFolderClick {
        void open(GalleryData.Folder folder);
    }

    private final List<GalleryData.Folder> data = new ArrayList<>();
    private final OnFolderClick listener;

    FolderAdapter(OnFolderClick listener) {
        this.listener = listener;
    }

    void submit(List<GalleryData.Folder> folders) {
        data.clear();
        data.addAll(folders);
        notifyDataSetChanged();
    }

    @NonNull
    @Override
    public VH onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
        View v = LayoutInflater.from(parent.getContext()).inflate(R.layout.item_folder, parent, false);
        return new VH(v);
    }

    @Override
    public void onBindViewHolder(@NonNull VH h, int position) {
        GalleryData.Folder f = data.get(position);
        h.name.setText(f.name);
        h.counts.setText(f.countsText());
        if (f.cover != null) {
            ThumbLoader.load(h.itemView.getContext(), f.cover, h.cover);
        }
        h.itemView.setOnClickListener(v -> listener.open(f));
    }

    @Override
    public int getItemCount() {
        return data.size();
    }

    static final class VH extends RecyclerView.ViewHolder {
        final ImageView cover;
        final TextView name;
        final TextView counts;

        VH(View v) {
            super(v);
            cover = v.findViewById(R.id.cover);
            name = v.findViewById(R.id.folderName);
            counts = v.findViewById(R.id.folderCounts);
        }
    }
}
