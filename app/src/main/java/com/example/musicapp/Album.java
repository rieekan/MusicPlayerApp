package com.example.musicapp;

import java.io.File;
import java.util.ArrayList;

public class Album {
    public String name;
    public String artist;
    public byte[] coverArt;
    public ArrayList<File> tracks = new ArrayList<>();
    // Parallel to tracks (same index) - the ID3 title tag, falling back to the filename
    // minus extension (same fallback TrackSelectionActivity's display already uses).
    // Added for the "new music" sync diff, which needs to match remote Artist/Album/Title
    // against what's already on disk - filenames alone aren't a reliable Title source.
    public ArrayList<String> trackTitles = new ArrayList<>();
}
