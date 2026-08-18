package com.example.musicapp;

import java.io.File;
import java.util.ArrayList;

public class Album {
    public String name;
    public String artist;
    public byte[] coverArt;
    public ArrayList<File> tracks = new ArrayList<>();
}
