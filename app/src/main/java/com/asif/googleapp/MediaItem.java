package com.asif.googleapp;

import android.net.Uri;

import java.io.File;

/** One photo or video from MediaStore, with the folder it lives in. */
final class MediaItem {
    final long id;
    final boolean isVideo;
    final String name;
    final String path;
    final String folderPath;
    final long dateAdded;
    final long size;
    final Uri uri;

    MediaItem(long id, boolean isVideo, String name, String path,
              long dateAdded, long size, Uri uri) {
        this.id = id;
        this.isVideo = isVideo;
        this.name = name == null ? "" : name;
        this.path = path;
        this.dateAdded = dateAdded;
        this.size = size;
        this.uri = uri;
        File parent = new File(path).getParentFile();
        this.folderPath = parent == null ? "" : parent.getAbsolutePath();
    }

    String folderName() {
        int slash = folderPath.lastIndexOf('/');
        return slash >= 0 ? folderPath.substring(slash + 1) : folderPath;
    }

    String key() {
        return uri.toString();
    }
}
