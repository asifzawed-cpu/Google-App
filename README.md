# Gallery Smart (Java + Python APK)

Repo: `https://github.com/asifzawed-cpu/Google-App.git`

## What the app does
- **Bottom tabs: Pictures · Videos · All.** Each tab lists folders that hold that media type.
- **Folders include subfolders.** Every photo/video on the phone is indexed by its real folder, at any depth.
- **Folder view:** thumbnail grid for one folder. Tap to open in your phone's viewer/player.
- **Manage:** long-press to select, Select all, then Delete. Android 11+ shows the system delete confirmation.
- **Refresh** (overflow menu) rescans MediaStore.
- **Summarizer** (overflow menu): the original Gemini summarizer with encrypted API key and offline SQLite cache (`gemini_cache.py`), unchanged.

## Stack
- Java 17, AndroidX, Material 1.12 (BottomNavigationView, RecyclerView)
- MediaStore for scanning; `loadThumbnail` (Android 10+) with MINI_KIND fallback for Android 8–9
- Chaquopy 15 (Python 3.11) for the summarizer
- minSdk 26, targetSdk 34

## Permissions
- Android 13+: `READ_MEDIA_IMAGES`, `READ_MEDIA_VIDEO`
- Android 8–12: `READ_EXTERNAL_STORAGE`
- `MANAGE_EXTERNAL_STORAGE`: only used by the Summarizer's "Grant Full Storage Access" button.

## Build (GitHub Actions)
1. Push to `main`. The `Build Gallery Smart APK` workflow runs automatically.
2. Open the run under **Actions** and download the **Gallery-Smart-apk** artifact (`Gallery-Smart.apk`).
3. Install it on the phone (allow installs from unknown sources).
