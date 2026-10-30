package com.example.musicapp;

import android.content.Context;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;

// DEF-13 (1.14.0) - cover art fetched from MusicAdmin (SyncClient.fetchArt) for albums whose own
// files carry none, kept on the phone so each album is asked for once. One file per album,
// named by a hash of its artist + name: "<hash>.img" holds the art; "<hash>.none" records that
// the server had none, and is honoured for MISSING_RETRY_MS before the album is asked again
// (art can appear on the server later).
public class AlbumArtStore {
    private static final long MISSING_RETRY_MS = 7L * 24 * 60 * 60 * 1000;

    private final File folder;

    public AlbumArtStore(Context context) {
        folder = new File(context.getFilesDir(), "album-art");
    }

    // The stored art, or null when there is none (or it can't be read).
    public byte[] load(Album album) {
        File f = file(album, ".img");
        if (!f.exists()) return null;
        // FileInputStream rather than java.nio.file.Files - minSdk 23 predates Files (API 26).
        try (FileInputStream in = new FileInputStream(f)) {
            ByteArrayOutputStream bytes = new ByteArrayOutputStream();
            byte[] buffer = new byte[8192];
            int read;
            while ((read = in.read(buffer)) != -1) bytes.write(buffer, 0, read);
            return bytes.toByteArray();
        } catch (IOException e) {
            return null;
        }
    }

    // The server said it has no art for this album within the last MISSING_RETRY_MS.
    public boolean recentlyMissing(Album album) {
        File f = file(album, ".none");
        return f.exists() && System.currentTimeMillis() - f.lastModified() < MISSING_RETRY_MS;
    }

    public void save(Album album, byte[] art) throws IOException {
        folder.mkdirs();
        try (FileOutputStream out = new FileOutputStream(file(album, ".img"))) {
            out.write(art);
        }
        file(album, ".none").delete();
    }

    public void markMissing(Album album) throws IOException {
        folder.mkdirs();
        File f = file(album, ".none");
        if (!f.exists()) f.createNewFile();
        f.setLastModified(System.currentTimeMillis());
    }

    private File file(Album album, String extension) {
        return new File(folder, hash(album.artist + "|" + album.name) + extension);
    }

    private static String hash(String key) {
        try {
            byte[] digest = MessageDigest.getInstance("SHA-1").digest(key.toLowerCase().getBytes(StandardCharsets.UTF_8));
            StringBuilder sb = new StringBuilder();
            for (byte b : digest) sb.append(String.format("%02x", b));
            return sb.toString();
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException("SHA-1 is unavailable", e);
        }
    }
}
