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

Two-activity app with no navigation library, ViewModel, or LiveData:

- **`MainActivity`** — entry point. Requests `READ_EXTERNAL_STORAGE` at runtime via the Dexter library, then recursively scans the filesystem for audio files and populates a `ListView` using an inline `BaseAdapter` subclass (`customAdapter`).

- **`PlayerActivity`** — receives the song list and current index via `Intent` extras. Manages a `MediaPlayer` instance directly (no Service), updates a `SeekBar` on a background `Thread` (500 ms poll), and displays elapsed/total time via a `Handler`.

- **`DatabaseHelper`** — empty stub class, currently unused.

## Key Implementation Notes

- The README says the app plays `.mp3`/`.wav` files, but `MainActivity.findSong()` actually filters for `.mp4` and `.webm` extensions. If adding support for other formats, update the filter conditions there.
- `PlayerActivity` manages `MediaPlayer` lifecycle entirely within the Activity — no background `Service`. Rotation or backgrounding will interrupt playback.
- Fast-forward and rewind seek by a fixed 1-second offset (`mediaPlayer.seekTo(position ± 1000)`).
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
