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
}
