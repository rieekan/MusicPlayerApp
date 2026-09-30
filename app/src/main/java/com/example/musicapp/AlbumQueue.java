package com.example.musicapp;

import java.io.File;
import java.util.ArrayList;
import java.util.List;

// The track order for one album's Play button - plain Java (no Android types) so it can be
// unit tested on the host. Tracks arrive already sorted by track number (buildAlbums() in
// MainActivity2), so this only walks them from track 1 to the last, then reports "done".
public class AlbumQueue {
    private final String albumKey;
    private final List<File> tracks;
    private final List<String> titles;
    private int index = 0;

    public AlbumQueue(String albumKey, List<File> tracks, List<String> titles) {
        this.albumKey = albumKey;
        this.tracks = new ArrayList<>(tracks);
        this.titles = new ArrayList<>(titles);
    }

    // Album name alone isn't unique (two artists can each have a "Greatest Hits"), so the
    // key pairs Artist with Album, joined by a character neither one can contain.
    public static String keyOf(String artist, String album) {
        return (artist == null ? "" : artist) + "\u0000" + (album == null ? "" : album);
    }

    public String getAlbumKey() {
        return albumKey;
    }

    public boolean isFor(String key) {
        return albumKey.equals(key);
    }

    public boolean isEmpty() {
        return tracks.isEmpty();
    }

    public int getIndex() {
        return index;
    }

    public File current() {
        return index < tracks.size() ? tracks.get(index) : null;
    }

    // Falls back to the filename when the parallel titles list is short, same fallback
    // Album.trackTitles itself uses.
    public String currentTitle() {
        File track = current();
        if (track == null) return null;
        String title = index < titles.size() ? titles.get(index) : null;
        return title != null ? title : track.getName();
    }

    // Moves to the next track. Returns false (and stays past the end) after the last track,
    // so the album plays through once and stops rather than looping.
    public boolean advance() {
        if (index < tracks.size()) index++;
        return index < tracks.size();
    }

    // Steps back one track. Returns false on track 1, which it stays on - the caller
    // restarts track 1 instead, same as every modern player's Previous button.
    public boolean previous() {
        if (index > 0 && index <= tracks.size()) {
            index--;
            return true;
        }
        return false;
    }

    // Starts from any track (a tap on a row in the Album Track List). Returns false, and
    // leaves the position alone, for an index outside the album.
    public boolean jumpTo(int newIndex) {
        if (newIndex < 0 || newIndex >= tracks.size()) return false;
        index = newIndex;
        return true;
    }

    public int size() {
        return tracks.size();
    }
}
