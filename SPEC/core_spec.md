# Core Spec

## Purpose

Personal Android music player used primarily for white noise and ambient audio during sleep. Simplicity and reliability are the priorities.

## Platform

- **Type:** Native Android (Java + XML)
- **Min SDK:** 21 | **Target SDK:** 32 | **Compile SDK:** 32
- **App ID:** `com.example.musicapp`
- **Version:** 1.1.10 (build 15) — managed in `version.properties`

## Supported File Types

`.webm`, `.mp4`

## Media Source

A single curated folder on device: `/storage/emulated/0/MusicPlayerApp/`
The app does not scan the broader filesystem. Files are managed manually via ADB.

## Features

- Browse and select audio files from the dedicated media folder
- Playback with looping enabled by default
- Play / Pause toggle
- Next / Previous track navigation
- Fast forward / Rewind (1-second increments)
- Seekbar with HH:MM:SS elapsed / total time display
- Audio focus management — auto-resumes after transient interruptions
- Version displayed in action bar: `Music App vMAJOR.MINOR.PATCH (build)`

## Bug Fixes Applied This Session

### 1 — 100% charge stops playback
**Root cause:** App never requested audio focus. When a charging-complete chime plays, Android issues `AUDIOFOCUS_LOSS_TRANSIENT`. Without a listener, MediaPlayer was paused by the system and never resumed.
**Fix:** `AudioManager.requestAudioFocus()` on start; `OnAudioFocusChangeListener` resumes on `AUDIOFOCUS_GAIN` unless user manually paused (`resumeOnFocusGain` flag).

### 2 — Back button crash (abend)
**Root cause:** `onDestroy()` set `mediaPlayer = null`, but the `updateseekbar` Thread (500ms loop calling `getCurrentPosition()`) and the time-display `Handler` (1s loop) were still running. Null dereference → unhandled `NullPointerException` crashed the process.
**Fix:** `onDestroy()` now calls `updateseekbar.interrupt()` and `handler.removeCallbacksAndMessages(null)` *before* releasing MediaPlayer. `InterruptedException` in the thread exits cleanly via `return`.

## Known Intentional Behaviors

- `AUDIOFOCUS_LOSS_TRANSIENT_CAN_DUCK` is ignored — white noise can duck without pausing
- Manual pause sets `resumeOnFocusGain = false` — system focus regain does not override user intent
- MediaPlayer is declared `static` — persists across Activity re-creation (original design, not changed)
