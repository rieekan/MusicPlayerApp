package com.example.musicapp;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import android.content.Context;

import java.io.BufferedReader;
import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;

// MusicAdmin's api/sync/media-index and api/sync/download (SyncController.cs), plus the
// app's own sign-in (api/app/login, api/app/logout - AppAuthController.cs). Since 1.13.0
// every call is signed in as the phone's User with its device token (AppSession) instead of
// the old shared X-Api-Key; a 401 means that token is gone and throws SignedOutException.
public class SyncClient {
    private static final String SERVER_BASE_URL = "https://music.bryanlloydpayneconsulting.com";

    // Whole-index fetch - artist omitted entirely, per SyncController's 2026-09-21 change
    // that lets this same endpoint answer "everything" instead of only a single-artist
    // slice. Throws on any failure; caller decides how to handle it (silent, same as
    // MainActivity2's other background checks).
    public static ArrayList<RemoteTrack> fetchAllTracks(Context context) throws IOException, JSONException {
        HttpURLConnection conn = null;
        try {
            URL url = new URL(SERVER_BASE_URL + "/api/sync/media-index");
            conn = (HttpURLConnection) url.openConnection();
            conn.setRequestMethod("GET");
            conn.setRequestProperty("Authorization", AppSession.bearerHeader(context));
            conn.setConnectTimeout(10000);
            conn.setReadTimeout(15000);

            int code = conn.getResponseCode();
            if (code == 401) {
                throw new SignedOutException("Signed out of MusicAdmin.");
            }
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
    public static void downloadTrack(Context context, RemoteTrack track, File destFile) throws IOException {
        HttpURLConnection conn = null;
        try {
            String url = SERVER_BASE_URL + "/api/sync/download"
                    + "?artist=" + java.net.URLEncoder.encode(track.artist, "UTF-8")
                    + "&title=" + java.net.URLEncoder.encode(track.title, "UTF-8");
            conn = (HttpURLConnection) new URL(url).openConnection();
            conn.setRequestMethod("GET");
            conn.setRequestProperty("Authorization", AppSession.bearerHeader(context));
            conn.setConnectTimeout(10000);
            conn.setReadTimeout(60000);

            int code = conn.getResponseCode();
            if (code == 401) {
                throw new SignedOutException("Signed out of MusicAdmin.");
            }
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

    // DEF-13 (1.14.0) - MusicAdmin's cover art for an album with none of its own: the track by
    // artist + title, else any track by artist on album (SyncController.Art). Null when the
    // server has none (404); throws on any other failure.
    public static byte[] fetchArt(Context context, String artist, String album, String title) throws IOException {
        HttpURLConnection conn = null;
        try {
            String url = SERVER_BASE_URL + "/api/sync/art"
                    + "?artist=" + java.net.URLEncoder.encode(artist, "UTF-8")
                    + "&album=" + java.net.URLEncoder.encode(album, "UTF-8")
                    + "&title=" + java.net.URLEncoder.encode(title, "UTF-8");
            conn = (HttpURLConnection) new URL(url).openConnection();
            conn.setRequestMethod("GET");
            conn.setRequestProperty("Authorization", AppSession.bearerHeader(context));
            conn.setConnectTimeout(10000);
            conn.setReadTimeout(15000);

            int code = conn.getResponseCode();
            if (code == 401) {
                throw new SignedOutException("Signed out of MusicAdmin.");
            }
            if (code == 404) {
                return null;
            }
            if (code != 200) {
                throw new IOException("Server returned " + code + " for cover art");
            }

            try (InputStream in = conn.getInputStream()) {
                java.io.ByteArrayOutputStream bytes = new java.io.ByteArrayOutputStream();
                byte[] buffer = new byte[8192];
                int read;
                while ((read = in.read(buffer)) != -1) bytes.write(buffer, 0, read);
                return bytes.toByteArray();
            }
        } finally {
            if (conn != null) conn.disconnect();
        }
    }

    // Signs this phone in with the User's own MusicAdmin username and password. Returns
    // {token, userName}; throws SignedOutException (message shown to the User) on a wrong
    // username or password.
    public static String[] login(String userName, String password, String deviceName) throws IOException, JSONException {
        HttpURLConnection conn = null;
        try {
            conn = (HttpURLConnection) new URL(SERVER_BASE_URL + "/api/app/login").openConnection();
            conn.setRequestMethod("POST");
            conn.setRequestProperty("Content-Type", "application/json; charset=utf-8");
            conn.setConnectTimeout(10000);
            conn.setReadTimeout(15000);
            conn.setDoOutput(true);

            JSONObject body = new JSONObject();
            body.put("userName", userName);
            body.put("password", password);
            body.put("deviceName", deviceName);
            try (OutputStream out = conn.getOutputStream()) {
                out.write(body.toString().getBytes(StandardCharsets.UTF_8));
            }

            int code = conn.getResponseCode();
            if (code == 401 || code == 400) {
                throw new SignedOutException("Invalid username or password.");
            }
            if (code != 200) {
                throw new IOException("Server returned " + code);
            }

            JSONObject json = new JSONObject(readStream(conn.getInputStream()));
            return new String[] { json.getString("token"), json.getString("userName") };
        } finally {
            if (conn != null) conn.disconnect();
        }
    }

    // Revokes this phone's token on the server (Sign out). Best effort - the caller clears
    // AppSession whether or not this reaches the server.
    public static void logout(Context context) throws IOException {
        HttpURLConnection conn = null;
        try {
            conn = (HttpURLConnection) new URL(SERVER_BASE_URL + "/api/app/logout").openConnection();
            conn.setRequestMethod("POST");
            conn.setRequestProperty("Authorization", AppSession.bearerHeader(context));
            conn.setConnectTimeout(10000);
            conn.setReadTimeout(10000);
            conn.setDoOutput(true);
            conn.getOutputStream().close();
            conn.getResponseCode();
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
