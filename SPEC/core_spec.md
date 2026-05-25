# Core Spec

## Purpose

Personal Android music player used primarily for white noise and ambient audio during sleep. Simplicity and reliability are the priorities.

## Platform

- **Type:** Native Android (Java + XML)
- **Min SDK:** 21 | **Target SDK:** 32 | **Compile SDK:** 32
- **App ID:** `com.example.musicapp`
- **Version:** 1.0

## Supported File Types

`.webm`, `.mp4`

## Media Source

A single curated folder on device: `/storage/emulated/0/MusicPlayerApp/`  
The app does not scan the broader filesystem.

## Features

- Browse and select audio files from the media folder
- Playback with looping enabled by default
- Play / Pause toggle
- Next / Previous track navigation
- Fast forward / Rewind (1-second increments)
- Seekbar with elapsed and total time display
- Audio focus management — resumes automatically after transient interruptions (notifications, calls, charge-complete chimes)

## Known Intentional Behaviors

- Audio focus loss (e.g., phone reaching 100% charge triggers a system chime) pauses playback and auto-resumes when focus is returned
- Manual pause by the user does NOT auto-resume on focus gain
- `AUDIOFOCUS_LOSS_TRANSIENT_CAN_DUCK` events are ignored — white noise can duck without pausing

## UI

- Song list: `MainActivity` — black background, compact card-based list
- Player: `PlayerActivity` — dark themed with background image, center play controls
- Version label: top-right corner of song list, electric blue, 50% opacity, 10sp
