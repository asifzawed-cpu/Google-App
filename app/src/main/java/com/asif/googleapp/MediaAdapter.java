package com.asif.googleapp;

import android.content.Context;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ImageView;

import androidx.annotation.NonNull;
import androidx.recyclerview.widget.RecyclerView;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

/** Thumbnail grid for one folder. Tap opens; long-press starts multi-select. */
final class MediaAdapter extends RecyclerView.Adapter<MediaAdapter.VH> {

    interface Listener {
        void onOpen(MediaItem item);

        void onSelectionChanged(int count);
    }

    private final Context ctx;
    private final Listener listener;
    private final List<MediaItem> items = new ArrayList<>();
    private final Set<String> selected = new LinkedHashSet<>();

    MediaAdapter(Context ctx, Listener listener) {
        this.ctx = ctx;
        this.listener = listener;
    }

    void submit(List<MediaItem> list) {
        items.clear();
        items.addAll(list);
        selected.clear();
        notifyDataSetChanged();
        listener.onSelectionChanged(0);
    }

    int selectedCount() {
        return selected.size();
    }

    List<MediaItem> selectedItems() {
        List<MediaItem> out = new ArrayList<>();
        for (MediaItem m : items) {
            if (selected.contains(m.key())) {
                out.add(m);
            }
        }
        return out;
    }

    void selectAll() {
        for (MediaItem m : items) {
            selected.add(m.key());
        }
        notifyDataSetChanged();
        listener.onSelectionChanged(selected.size());
    }

    void clearSelection() {
        selected.clear();
        notifyDataSetChanged();
        listener.onSelectionChanged(0);
    }

    void remove(List<MediaItem> gone) {
        Set<String> keys = new HashSet<>();
        for (MediaItem m : gone) {
            keys.add(m.key());
        }
        items.removeIf(m -> keys.contains(m.key()));
        selected.clear();
        notifyDataSetChanged();
        listener.onSelectionChanged(0);
    }

    private void toggle(int pos) {
        if (pos == RecyclerView.NO_POSITION || pos >= items.size()) {
            return;
        }
        String k = items.get(pos).key();
        if (!selected.add(k)) {
            selected.remove(k);
        }
        notifyItemChanged(pos);
        listener.onSelectionChanged(selected.size());
    }

    @NonNull
    @Override
    public VH onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
        View v = LayoutInflater.from(parent.getContext()).inflate(R.layout.item_media, parent, false);
        return new VH(v);
    }

    @Override
    public void onBindViewHolder(@NonNull VH h, int position) {
        MediaItem m = items.get(position);
        ThumbLoader.load(ctx, m, h.thumb);
        h.badge.setVisibility(m.isVideo ? View.VISIBLE : View.GONE);
        h.overlay.setVisibility(selected.contains(m.key()) ? View.VISIBLE : View.GONE);
        h.itemView.setOnClickListener(v -> {
            if (selected.isEmpty()) {
                listener.onOpen(m);
            } else {
                toggle(h.getBindingAdapterPosition());
            }
        });
        h.itemView.setOnLongClickListener(v -> {
            toggle(h.getBindingAdapterPosition());
            return true;
        });
    }

    @Override
    public int getItemCount() {
        return items.size();
    }

    static final class VH extends RecyclerView.ViewHolder {
        final ImageView thumb;
        final ImageView badge;
        final View overlay;

        VH(View v) {
            super(v);
            thumb = v.findViewById(R.id.thumb);
            badge = v.findViewById(R.id.badge);
            overlay = v.findViewById(R.id.overlay);
        }
    }
}
