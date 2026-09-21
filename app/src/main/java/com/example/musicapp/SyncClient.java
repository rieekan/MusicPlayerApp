package com.example.musicapp;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.io.BufferedReader;
import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;

// MusicAdmin's api/sync/media-index and api/sync/download - the same X-Api-Key-gated
// endpoints BLPC.MediaManager.exe's `pull` command already talks to (SyncController.cs),
// reused here instead of standing up a separate mobile-auth scheme just for this app.
public class SyncClient {
    private static final String SERVER_BASE_URL = "https://music.bryanlloydpayneconsulting.com";

    // Whole-index fetch - artist omitted entirely, per SyncController's 2026-09-21 change
    // that lets this same endpoint answer "everything" instead of only a single-artist
    // slice. Throws on any failure; caller decides how to handle it (silent, same as
    // MainActivity2's other background checks).
    public static ArrayList<RemoteTrack> fetchAllTracks() throws IOException, JSONException {
        HttpURLConnection conn = null;
        try {
            URL url = new URL(SERVER_BASE_URL + "/api/sync/media-index");
            conn = (HttpURLConnection) url.openConnection();
            conn.setRequestMethod("GET");
            conn.setRequestProperty("X-Api-Key", BuildConfig.SYNC_API_KEY);
            conn.setConnectTimeout(10000);
            conn.setReadTimeout(15000);

            int code = conn.getResponseCode();
            if (code != 200) {
                throw new IOException("Server returned " + code + " for " + url);
            }

            String body = readStream(conn.getInputStream());
            JSONObject json = new JSONObject(body);
            JSONArray tracksJson = json.getJSONArray("tracks");

            ArrayList<RemoteTrack> tracks = new ArrayList<>();
            for (int i = 0; i < tracksJson.length(); i++) {
                JSONObject t = tracksJson.getJSONObject(i);
                RemoteTrack track = new RemoteTrack();
                track.artist = t.optString("artist", null);
                track.album = t.isNull("album") ? null : t.optString("album", null);
                track.title = t.optString("title", null);
                track.dateAdded = t.optString("dateAdded", null);
                if (track.artist != null && track.title != null) {
                    tracks.add(track);
                }
            }
            return tracks;
        } finally {
            if (conn != null) conn.disconnect();
        }
    }

    // Streams one track's mp3 bytes to destFile (parent directories created if needed).
    // Deletes a partial file on failure so a half-written mp3 never looks "downloaded."
    public static void downloadTrack(RemoteTrack track, File destFile) throws IOException {
        HttpURLConnection conn = null;
        try {
            String url = SERVER_BASE_URL + "/api/sync/download"
                    + "?artist=" + java.net.URLEncoder.encode(track.artist, "UTF-8")
                    + "&title=" + java.net.URLEncoder.encode(track.title, "UTF-8");
            conn = (HttpURLConnection) new URL(url).openConnection();
            conn.setRequestMethod("GET");
            conn.setRequestProperty("X-Api-Key", BuildConfig.SYNC_API_KEY);
            conn.setConnectTimeout(10000);
            conn.setReadTimeout(60000);

            int code = conn.getResponseCode();
            if (code != 200) {
                throw new IOException("Server returned " + code + " for " + url);
            }

            File parent = destFile.getParentFile();
            if (parent != null) parent.mkdirs();

            try (InputStream in = conn.getInputStream();
                 FileOutputStream out = new FileOutputStream(destFile)) {
                byte[] buffer = new byte[8192];
                int read;
                while ((read = in.read(buffer)) != -1) {
                    out.write(buffer, 0, read);
                }
            } catch (IOException e) {
                destFile.delete();
                throw e;
            }
        } finally {
            if (conn != null) conn.disconnect();
        }
    }

    private static String readStream(InputStream is) throws IOException {
        StringBuilder sb = new StringBuilder();
        try (BufferedReader reader = new BufferedReader(new InputStreamReader(is, StandardCharsets.UTF_8))) {
            String line;
            while ((line = reader.readLine()) != null) sb.append(line);
        }
        return sb.toString();
    }
}
