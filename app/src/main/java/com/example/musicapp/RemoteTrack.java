package com.example.musicapp;

import java.io.Serializable;

// One track entry from MusicAdmin's api/sync/media-index response - just the fields the
// "new music" sync/diff/download flow actually needs, not the full MediaCacheTrack shape
// (durationSeconds, releaseYear, sources, ... are irrelevant here). Serializable to travel
// as an Intent extra the same way MainActivity2/TrackSelectionActivity already pass
// ArrayList<File> around.
public class RemoteTrack implements Serializable {
    public String artist;
    public String album;
    public String title;
    public String dateAdded;

    public String albumOrDefault() {
        return (album == null || album.trim().isEmpty()) ? "(no album)" : album;
    }

    // US (2026-09-21, per Bryan) - no incomplete .mp3 files in the app: a track
    // missing Artist/Album/Title in the server's own Media Index (the MusicAdmin Requests
    // feature's Bandcamp-canonical-source work reduces how often this happens for NEW
    // requests going forward, but plenty of older entries still lack one) should never be
    // offered for download here at all, not just downloaded with a placeholder.
    public boolean hasCompleteMetadata() {
        return notBlank(artist) && notBlank(album) && notBlank(title);
    }

    private static boolean notBlank(String s) {
        return s != null && !s.trim().isEmpty();
    }
}
