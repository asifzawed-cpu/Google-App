# Gallery Smart (Java + Python APK)

Target repo: `https://github.com/asifzawed-cpu/Google-App.git`

## Phase 1 Included
- App & APK name: **Gallery Smart** (`Gallery-Smart.apk`)
- 100% Java + Python (Chaquopy 3.11)
- Encrypted Gemini API key storage
- Offline SQLite cache (`gemini_cache.py`) so repeat requests skip API calls
- Read-Aloud (Android TTS) + Full Storage permission button (in the Summarizer screen)
- GitHub Actions cloud APK builder (`.github/workflows/build-apk.yml`)
- Libraries pre-wired for Phase 2/3: Media3 (ExoPlayer + Transformer) and ML Kit OCR

## Phase 2 Included (Gallery)
- **Bottom tabs: Pictures · Videos · All.** Each lists folders that hold that media type.
- **Folders include subfolders.** Every photo/video is grouped by its real folder, at any depth.
- **In-app video player:** tapping a video plays it with Media3 ExoPlayer and resumes after rotation.
- **Folder view:** thumbnail grid for one folder; tap to open in your phone's viewer/player.
- **Manage:** long-press to select, Select all, then Delete (Android 11+ shows the system confirmation).
- **Refresh** (overflow menu) rescans the phone.
- **Stage View** (overflow menu): full-screen slideshow with slow zoom/pan. Modes: Play all photos, Folder play, and Search & play similar (local SQLite index of name, date, folder; OCR text and Gemini tags are reserved columns for the next steps).
- **Video Creator** (overflow menu): pick photos and clips, optional music and caption, then a 9:16, 16:9 or 1:1 preset. Media3 Transformer exports an MP4 to Movies/GallerySmart with a Share button. Photos get 3 seconds each. Needs Android 10 or newer.
- **Summarizer** (overflow menu) opens the Phase 1 screen.

## Direct download link
Every push to `main` rebuilds the APK and replaces it on the `latest-apk` release:
https://github.com/asifzawed-cpu/google-app/releases/download/latest-apk/Gallery-Smart.apk

## Quick Upload & Download Steps
1. Upload the extracted files from this ZIP to `https://github.com/asifzawed-cpu/Google-App.git` (branch `main`).
2. Open the **Actions** tab on GitHub — the `Build Gallery Smart APK` workflow starts automatically.
3. Click the finished run and download **Gallery-Smart-apk** (`Gallery-Smart.apk`) to install on your phone.

## Stack and permissions
- Java 17, AndroidX, Material 1.12, minSdk 26, targetSdk 34
- Android 13+: `READ_MEDIA_IMAGES`, `READ_MEDIA_VIDEO`; Android 8–12: `READ_EXTERNAL_STORAGE`
- `MANAGE_EXTERNAL_STORAGE`: only the Summarizer's Full Storage button uses it.
