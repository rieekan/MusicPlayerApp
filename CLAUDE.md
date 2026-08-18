# CLAUDE.md

This file provides guidance to Claude Code (claude.ai/code) when working with code in this repository.

## Overview

Native Android music player app (Java + XML). Scans external storage for audio files, lists them, and plays them via Android's `MediaPlayer` API. Min SDK 21, Target/Compile SDK 32, app ID `com.example.musicapp`.

## Build & Run Commands

```bash
# Build debug APK
./gradlew assembleDebug

# Build release APK
./gradlew assembleRelease

# Install on connected device/emulator
./gradlew installDebug

# Run unit tests (local JVM)
./gradlew test

# Run instrumented tests (requires connected device/emulator)
./gradlew connectedAndroidTest

# Run a single unit test class
./gradlew test --tests "com.example.musicapp.ExampleUnitTest"

# Clean build
./gradlew clean
```

Use `gradlew.bat` instead of `./gradlew` on Windows CMD. Android SDK path is configured in `local.properties`.

## Architecture

Four-activity app with no navigation library, ViewModel, or LiveData:

- **`MainActivity2`** — entry point (launcher). Requests `READ_EXTERNAL_STORAGE` at runtime via the Dexter library, recursively scans the filesystem for audio files, groups them into `Album`s, and populates a 2-column `GridView` using an inline `BaseAdapter` subclass (`albumAdapter`).

- **`MainActivity`** — the original flat-list entry point. Still present and functional but no longer wired to the `LAUNCHER` intent-filter; kept as a reference/rollback copy of the pre-Albums UI.

- **`TrackSelectionActivity`** — receives one album's track list (`ArrayList<File>`) plus album/artist name via `Intent` extras, and shows them in a `ListView` (same row layout/adapter pattern as `MainActivity`'s original list). Tapping a track launches `PlayerActivity` exactly as `MainActivity` used to.

- **`PlayerActivity`** — receives the song list and current index via `Intent` extras. Manages a `MediaPlayer` instance directly (no Service), updates a `SeekBar` on a background `Thread` (500 ms poll), and displays elapsed/total time via a `Handler`.

- **`Album`** — plain data holder (`name`, `artist`, `coverArt` bytes, `tracks`) used to group scanned files for the grid.

- **`DatabaseHelper`** — empty stub class, currently unused.

## Key Implementation Notes

- `findSong()` (duplicated in `MainActivity`, `MainActivity2`) filters for `.mp4`, `.webm`, and `.mp3` extensions (`.wav` matching is present but commented out). If adding support for other formats, update the filter conditions in both places.
- `MainActivity2.buildAlbums()` groups tracks by the `MediaMetadataRetriever` `ALBUM` tag (embedded cover art via `getEmbeddedPicture()`), falling back to the containing folder name when a file has no album tag. Files with no tags that all live in one flat folder will collapse into a single album — this is a data/organization issue, not a bug.
- `PlayerActivity` manages `MediaPlayer` lifecycle entirely within the Activity — no background `Service`. Rotation or backgrounding will interrupt playback.
- Song list and current position are passed between activities as `ArrayList<File>` and `int` extras on the `Intent`.

## App Icon

Black tenor/C-clef on white, generated from a real music-notation font (not a plain Unicode glyph — the Unicode C-clef codepoint is unimplemented in every available font). Fully reproducible from files in this repo, no network needed: `python TOOLING/icon/generate_icon.py` (see `TOOLING/icon/generate_icon.py` docstring and `memory/project_app_icon.md` for the why/how).

## Dependencies

| Library | Purpose |
|---|---|
| `com.karumi:dexter:6.2.3` | Runtime permission dialogs |
| `androidx.appcompat:appcompat:1.4.2` | Activity base class, themes |
| `com.google.android.material:material:1.6.1` | Material theming, CardView |
| `androidx.constraintlayout:constraintlayout:2.1.4` | Layouts |
