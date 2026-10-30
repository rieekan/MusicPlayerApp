package com.example.musicapp;

import androidx.annotation.NonNull;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.content.FileProvider;
import androidx.swiperefreshlayout.widget.SwipeRefreshLayout;

import android.Manifest;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.ServiceConnection;
import android.content.pm.PackageManager;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.media.MediaMetadataRetriever;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.Environment;
import android.os.IBinder;
import android.provider.Settings;
import android.view.Menu;
import android.view.MenuItem;
import android.view.View;
import android.view.ViewGroup;
import android.widget.AdapterView;
import android.widget.BaseAdapter;
import android.widget.Button;
import android.widget.GridView;
import android.widget.ImageButton;
import android.widget.ImageView;
import android.widget.TextView;
import android.widget.Toast;

import com.karumi.dexter.Dexter;
import com.karumi.dexter.PermissionToken;
import com.karumi.dexter.listener.PermissionDeniedResponse;
import com.karumi.dexter.listener.PermissionGrantedResponse;
import com.karumi.dexter.listener.PermissionRequest;
import com.karumi.dexter.listener.single.PermissionListener;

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
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.Set;

public class MainActivity2 extends AppCompatActivity {

    // MusicAdmin hosts the app's update check and APK (1.11.0) - both signed in with this
    // phone's device token (1.13.0), same as SyncClient's new-music endpoints. No ".apk" at the end of the
    // download URL, so Cloudflare doesn't cache (and serve stale) the file by extension.
    private static final String VERSION_CHECK_URL = "https://music.bryanlloydpayneconsulting.com/api/sync/app-version/musicplayer";
    private static final String APK_DOWNLOAD_URL = "https://music.bryanlloydpayneconsulting.com/api/sync/app-download/musicplayer";

    GridView gridView;
    SwipeRefreshLayout swipeRefresh;
    ArrayList<Album> albums;
    albumAdapter albumAdapter;
    private int currentVersionCode = -1;
    // DEF-13 - cover art from MusicAdmin for albums whose files carry none.
    private AlbumArtStore albumArtStore;
    private boolean fetchingArt;
    private File pendingInstallApk;

    // Bound while this screen is started, so each tile's Play/Pause icon can follow the
    // album playback service's state.
    private AlbumPlaybackService albumPlayback;
    private final AlbumPlaybackService.StateListener albumPlaybackListener = (state, albumKey) -> {
        if (albumAdapter != null) albumAdapter.notifyDataSetChanged();
    };
    private final ServiceConnection albumPlaybackConnection = new ServiceConnection() {
        @Override
        public void onServiceConnected(ComponentName name, IBinder service) {
            albumPlayback = ((AlbumPlaybackService.LocalBinder) service).getService();
            albumPlayback.addListener(albumPlaybackListener);
            if (albumAdapter != null) albumAdapter.notifyDataSetChanged();
        }

        @Override
        public void onServiceDisconnected(ComponentName name) {
            albumPlayback = null;
            if (albumAdapter != null) albumAdapter.notifyDataSetChanged();
        }
    };

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        // 1.13.0 - every MusicAdmin call is signed in as a real User, so a phone with no
        // device token signs in first.
        if (!AppSession.isSignedIn(this)) {
            startActivity(new Intent(this, LoginActivity.class));
            finish();
            return;
        }
        setContentView(R.layout.activity_main2);
        albumArtStore = new AlbumArtStore(this);
        gridView = findViewById(R.id.gridAlbums);
        swipeRefresh = findViewById(R.id.swipeRefreshAlbums);
        // A pull-down also re-checks for a new app version - onCreate's check below only
        // runs when this screen is first created, not when the app is reopened from the
        // background.
        swipeRefresh.setOnRefreshListener(() -> {
            displayAlbums(this::checkForNewMusic);
            checkForUpdate();
        });

        try {
            android.content.pm.PackageInfo pInfo = getPackageManager().getPackageInfo(getPackageName(), 0);
            currentVersionCode = pInfo.versionCode;
            String title = "Music App v" + pInfo.versionName + " (" + pInfo.versionCode + ") - " + AppSession.getUserName(this);
            getSupportActionBar().setTitle(title);
        } catch (PackageManager.NameNotFoundException ignored) {}

        runtimePermission();
        checkForUpdate();
    }

    @Override
    protected void onStart() {
        super.onStart();
        bindService(new Intent(this, AlbumPlaybackService.class), albumPlaybackConnection, Context.BIND_AUTO_CREATE);
    }

    @Override
    protected void onStop() {
        if (albumPlayback != null) {
            albumPlayback.removeListener(albumPlaybackListener);
            albumPlayback = null;
        }
        unbindService(albumPlaybackConnection);
        super.onStop();
    }

    // DEF-12 - coming back to this screen (from the background, or from an album or the
    // New Music list) rescans local files and asks the server again; onCreate only runs
    // once per process, which can live for days. albums is null until the storage
    // permission has been granted and the first scan has run.
    @Override
    protected void onRestart() {
        super.onRestart();
        if (albums == null) return;
        displayAlbums(this::checkForNewMusic);
        checkForUpdate();
    }

    public void runtimePermission()
    {
        Dexter.withContext(this).withPermission(Manifest.permission.READ_EXTERNAL_STORAGE)
            .withListener(new PermissionListener() {
                @Override
                public void onPermissionGranted(PermissionGrantedResponse permissionGrantedResponse) {
                    displayAlbums(MainActivity2.this::checkForNewMusic);
                }

                @Override
                public void onPermissionDenied(PermissionDeniedResponse permissionDeniedResponse) {

                }

                @Override
                public void onPermissionRationaleShouldBeShown(PermissionRequest permissionRequest, PermissionToken permissionToken) {
                    permissionToken.continuePermissionRequest();
                }
            }).check();
    }

    public ArrayList<File> findSong(File file) {
        ArrayList<File> arrayList = new ArrayList<>();
        File [] files = file.listFiles();
        if(files != null) {
            for (File singlefile : files) {
                if (singlefile.isDirectory() && !singlefile.isHidden()) {
                    arrayList.addAll(findSong(singlefile));
                } else {
                    if (singlefile.getName().endsWith(".mp4")) {
                        arrayList.add(singlefile);
                    } else
                        if (singlefile.getName().endsWith(".webm")) {
                        arrayList.add(singlefile);
                    } else
                        if (singlefile.getName().endsWith(".mp3")) {
                        arrayList.add(singlefile);
                    }
                }
            }
        }
        return arrayList;
    }

    // DEF-12 follow-up - the file/ID3 scan runs on a background thread (on the UI thread it
    // froze the screen for ~2 s on every return to the app); the grid is redrawn, and then
    // `afterwards` runs, back on the UI thread once the scan is done.
    void displayAlbums(Runnable afterwards)
    {
        new Thread(() -> {
            ArrayList<Album> scanned = scanAlbums();
            runOnUiThread(() -> {
                if (isFinishing() || isDestroyed()) return;
                showAlbums(scanned);
                afterwards.run();
                fetchMissingArt();
            });
        }).start();
    }

    // Scans both storage roots and groups the files into albums. Touches no views.
    private ArrayList<Album> scanAlbums()
    {
        File musicFolder = new File(Environment.getExternalStorageDirectory(), "MusicPlayerApp");
        ArrayList<File> mySongs = findSong(musicFolder);
        // App-specific external storage (getExternalFilesDir) - where SyncClient-downloaded
        // "new music" tracks land (2026-09-21). No storage permission needed for this
        // location on any Android version, unlike the public folder above, but it also isn't
        // covered by that scan - both roots have to be searched or downloaded tracks would
        // never show up here after they land.
        File appSongsFolder = getExternalFilesDir(null);
        if (appSongsFolder != null) {
            mySongs.addAll(findSong(appSongsFolder));
        }
        ArrayList<Album> scanned = buildAlbums(mySongs);
        // DEF-13 - art fetched from MusicAdmin earlier, for albums whose files carry none.
        for (Album album : scanned) {
            if (album.coverArt == null) album.coverArt = albumArtStore.load(album);
        }
        return scanned;
    }

    // DEF-13 - asks MusicAdmin, one album at a time in the background, for the art of each album
    // that still has none (and that the server didn't recently say it lacks); each answer is
    // stored on the phone and its tile redrawn. Failures are counted and reported once.
    private void fetchMissingArt()
    {
        if (fetchingArt || albums == null) return;
        ArrayList<Album> missing = new ArrayList<>();
        for (Album album : albums) {
            if (album.coverArt == null && !album.trackTitles.isEmpty()
                    && !"Unknown Artist".equals(album.artist) && !albumArtStore.recentlyMissing(album)) {
                missing.add(album);
            }
        }
        if (missing.isEmpty()) return;

        fetchingArt = true;
        new Thread(() -> {
            int failures = 0;
            String lastReason = null;
            try {
                for (Album album : missing) {
                    try {
                        byte[] art = SyncClient.fetchArt(this, album.artist, album.name, album.trackTitles.get(0));
                        if (art == null) {
                            albumArtStore.markMissing(album);
                            continue;
                        }
                        albumArtStore.save(album, art);
                        runOnUiThread(() -> {
                            album.coverArt = art;
                            if (albumAdapter != null) albumAdapter.notifyDataSetChanged();
                        });
                    } catch (SignedOutException e) {
                        runOnUiThread(this::returnToSignIn);
                        return;
                    } catch (IOException e) {
                        failures++;
                        lastReason = e.getMessage() == null ? e.getClass().getSimpleName() : e.getMessage();
                    }
                }
            } finally {
                runOnUiThread(() -> fetchingArt = false);
            }
            if (failures > 0) {
                String message = "Couldn't load cover art for " + failures + (failures == 1 ? " album: " : " albums: ") + lastReason;
                runOnUiThread(() -> Toast.makeText(this, message, Toast.LENGTH_LONG).show());
            }
        }).start();
    }

    // Puts a scan's albums on the album grid.
    private void showAlbums(ArrayList<Album> scanned)
    {
        // A rescan (pull-down, or coming back to the app) keeps the grid where it was
        // scrolled to instead of jumping back to the top.
        int firstVisible = albums == null ? 0 : gridView.getFirstVisiblePosition();
        albums = scanned;

        albumAdapter = new albumAdapter();
        gridView.setAdapter(albumAdapter);
        if (firstVisible > 0 && !albums.isEmpty()) {
            gridView.setSelection(Math.min(firstVisible, albums.size() - 1));
        }
        gridView.setOnItemClickListener(new AdapterView.OnItemClickListener() {
            @Override
            public void onItemClick(AdapterView<?> adapterView, View view, int i, long l) {
                Album album = albums.get(i);
                startActivity(new Intent(getApplicationContext(), TrackSelectionActivity.class)
                        .putExtra("tracks", album.tracks)
                        .putExtra("trackTitles", album.trackTitles)
                        .putExtra("albumName", album.name)
                        .putExtra("albumArtist", album.artist));
            }
        });

        // The rescan is done by the time control gets here, so the pull-to-refresh spinner
        // can stop now. displayAlbums() then starts checkForNewMusic(); its network
        // round-trip runs in the background and updates the banner later.
        swipeRefresh.setRefreshing(false);
    }

    // Groups the flat file scan into albums using embedded ID3 tags, falling back to the
    // containing folder name when a file has no album tag (e.g. an untagged rip organized by folder).
    private ArrayList<Album> buildAlbums(ArrayList<File> songs) {
        LinkedHashMap<String, Album> byName = new LinkedHashMap<>();
        // File.listFiles() (the source of `songs`, via findSong()) makes no ordering
        // guarantee - track numbers are captured here, in the same metadata pass, so each
        // album's tracks can be sorted into real track order below instead of filesystem order.
        HashMap<File, Integer> trackNumbers = new HashMap<>();
        // Same ordering hazard as trackNumbers above - captured per-file here, then read
        // back out AFTER album.tracks is sorted below, so trackTitles stays index-aligned
        // with the now-reordered tracks list instead of the original scan order.
        HashMap<File, String> trackTitlesByFile = new HashMap<>();
        MediaMetadataRetriever retriever = new MediaMetadataRetriever();

        for (File song : songs) {
            String albumName = null;
            String artistName = null;
            String titleTag = null;
            byte[] art = null;
            Integer trackNumber = null;
            try {
                retriever.setDataSource(song.getAbsolutePath());
                albumName = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_ALBUM);
                artistName = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_ARTIST);
                titleTag = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_TITLE);
                art = retriever.getEmbeddedPicture();
                trackNumber = parseTrackNumber(retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_CD_TRACK_NUMBER));
            } catch (Exception ignored) {}

            if (albumName == null || albumName.trim().isEmpty()) {
                albumName = (song.getParentFile() != null) ? song.getParentFile().getName() : "Unknown Album";
            }
            if (artistName == null || artistName.trim().isEmpty()) {
                artistName = "Unknown Artist";
            }
            String title = (titleTag != null && !titleTag.trim().isEmpty())
                    ? titleTag
                    : song.getName().replaceFirst("\\.(mp3|wav|mp4|webm)$", "");

            Album album = byName.get(albumName);
            if (album == null) {
                album = new Album();
                album.name = albumName;
                album.artist = artistName;
                byName.put(albumName, album);
            }
            if (album.coverArt == null && art != null) {
                album.coverArt = art;
            }
            album.tracks.add(song);
            trackNumbers.put(song, trackNumber);
            trackTitlesByFile.put(song, title);
        }

        retriever.release();

        for (Album album : byName.values()) {
            Collections.sort(album.tracks, (a, b) -> {
                Integer ta = trackNumbers.get(a);
                Integer tb = trackNumbers.get(b);
                if (ta == null && tb == null) return 0;
                if (ta == null) return 1;  // untagged tracks sort after tagged ones, not scrambled among them
                if (tb == null) return -1;
                return Integer.compare(ta, tb);
            });
            for (File song : album.tracks) {
                album.trackTitles.add(trackTitlesByFile.get(song));
            }
        }

        return new ArrayList<>(byName.values());
    }

    // MediaMetadataRetriever reports the CD track number as "N" or "N/Total" - either form
    // is valid ID3, so the "/Total" part (if present) is stripped before parsing.
    private Integer parseTrackNumber(String raw) {
        if (raw == null) return null;
        String numPart = raw.contains("/") ? raw.substring(0, raw.indexOf('/')) : raw;
        try {
            return Integer.parseInt(numPart.trim());
        } catch (NumberFormatException e) {
            return null;
        }
    }

    class albumAdapter extends BaseAdapter
    {
        @Override
        public int getCount() {
            return albums.size();
        }

        @Override
        public Object getItem(int i) {
            return albums.get(i);
        }

        @Override
        public long getItemId(int i) {
            return i;
        }

        @Override
        public View getView(int i, View view, ViewGroup viewGroup) {
            View myView = getLayoutInflater().inflate(R.layout.grid_item_album, null);
            ImageView imgArt = myView.findViewById(R.id.imgAlbumArt);
            TextView txtTitle = myView.findViewById(R.id.txtAlbumTitle);
            TextView txtArtist = myView.findViewById(R.id.txtAlbumArtist);

            Album album = albums.get(i);
            txtTitle.setText(album.name);
            txtArtist.setText(album.artist);

            Bitmap art = (album.coverArt != null)
                    ? BitmapFactory.decodeByteArray(album.coverArt, 0, album.coverArt.length)
                    : null;
            if (art != null) {
                imgArt.setImageBitmap(art);
            } else {
                imgArt.setImageResource(R.mipmap.ic_launcher);
            }

            ImageButton btnPlay = myView.findViewById(R.id.imgAlbumPlay);
            String albumKey = AlbumQueue.keyOf(album.artist, album.name);
            boolean playingThisAlbum = albumPlayback != null
                    && albumPlayback.getState() == AlbumPlaybackService.State.PLAYING
                    && albumKey.equals(albumPlayback.getAlbumKey());
            btnPlay.setImageResource(playingThisAlbum ? R.drawable.ic_album_pause : R.drawable.ic_album_play);
            btnPlay.setContentDescription(playingThisAlbum ? "Pause album" : "Play album");
            btnPlay.setOnClickListener(v -> onAlbumPlayClicked(album, albumKey));

            return myView;
        }
    }

    // Same album: Pause while playing, resume where it paused otherwise. A different album
    // replaces whatever was playing and starts at track 1.
    private void onAlbumPlayClicked(Album album, String albumKey) {
        if (albumPlayback == null) return;
        if (albumKey.equals(albumPlayback.getAlbumKey())
                && albumPlayback.getState() != AlbumPlaybackService.State.IDLE) {
            albumPlayback.toggle();
            return;
        }
        // Started (not only bound) so playback outlives this screen's binding.
        startService(new Intent(this, AlbumPlaybackService.class));
        albumPlayback.playAlbum(albumKey, album.name, album.artist, album.tracks, album.trackTitles);
    }

    // Builds the "already have this" lookup for the new-music diff: one lowercased
    // "artist|album|title" key per locally-scanned track. albums/trackTitles are already
    // populated by the time checkForNewMusic() calls this - displayAlbums() runs it only
    // after the scan (both storage roots) is on the grid.
    private Set<String> buildLocalTrackKeys() {
        Set<String> keys = new HashSet<>();
        for (Album album : albums) {
            for (String title : album.trackTitles) {
                keys.add(localTrackKey(album.artist, album.name, title));
            }
        }
        return keys;
    }

    private String localTrackKey(String artist, String album, String title) {
        return (artist == null ? "" : artist.trim().toLowerCase())
                + "|" + (album == null ? "" : album.trim().toLowerCase())
                + "|" + (title == null ? "" : title.trim().toLowerCase());
    }

    // US (2026-09-21) - fetches the server's whole Media Index and diffs it against what's
    // already on disk (both storage roots - see displayAlbums()). Any remote track whose
    // Artist/Album/Title doesn't match something local is "new". DEF-12 - a failure shows a
    // short message saying why, so it never looks like "no new music".
    private void checkForNewMusic() {
        Set<String> localKeys = buildLocalTrackKeys();

        new Thread(() -> {
            try {
                ArrayList<RemoteTrack> remoteTracks = SyncClient.fetchAllTracks(this);
                ArrayList<RemoteTrack> newTracks = new ArrayList<>();
                for (RemoteTrack track : remoteTracks) {
                    // No incomplete .mp3 files in the app - a track with a missing
                    // Artist/Album/Title in the server's own index is never offered here,
                    // full stop, rather than downloaded with a placeholder value.
                    if (!track.hasCompleteMetadata()) continue;

                    String key = localTrackKey(track.artist, track.albumOrDefault(), track.title);
                    if (!localKeys.contains(key)) {
                        newTracks.add(track);
                    }
                }

                if (!newTracks.isEmpty()) {
                    // Newest first, per the ask - dateAdded is an ISO-8601 UTC string
                    // (MediaCacheTrack.DateAdded), which sorts lexicographically identically
                    // to chronologically, so no date parsing is needed here.
                    Collections.sort(newTracks, (a, b) -> {
                        String da = a.dateAdded == null ? "" : a.dateAdded;
                        String db = b.dateAdded == null ? "" : b.dateAdded;
                        return db.compareTo(da);
                    });
                    runOnUiThread(() -> showNewMusicBanner(newTracks));
                }
            } catch (SignedOutException e) {
                runOnUiThread(this::returnToSignIn);
            } catch (IOException | JSONException e) {
                runOnUiThread(() -> showCheckFailed("new music", e));
            }
        }).start();
    }

    // DEF-12 - a background server check that failed: say which one and why, without
    // blocking the screen.
    private void showCheckFailed(String what, Exception e) {
        String reason = e.getMessage() == null ? e.getClass().getSimpleName() : e.getMessage();
        Toast.makeText(this, "Couldn't check for " + what + ": " + reason, Toast.LENGTH_LONG).show();
    }

    private void showNewMusicBanner(ArrayList<RemoteTrack> newTracks) {
        View banner = findViewById(R.id.bannerNewMusic);
        TextView txtBanner = findViewById(R.id.txtNewMusicBanner);
        View btnDismiss = findViewById(R.id.btnDismissBanner);

        txtBanner.setText("Download new music? (" + newTracks.size() + ")");
        banner.setVisibility(View.VISIBLE);

        txtBanner.setOnClickListener(v -> {
            startActivity(new Intent(getApplicationContext(), NewMusicActivity.class)
                    .putExtra("newTracks", newTracks));
        });
        btnDismiss.setOnClickListener(v -> banner.setVisibility(View.GONE));
    }

    private void checkForUpdate() {
        if (currentVersionCode < 0) return;

        new Thread(() -> {
            HttpURLConnection conn = null;
            try {
                URL url = new URL(VERSION_CHECK_URL);
                conn = (HttpURLConnection) url.openConnection();
                conn.setRequestMethod("GET");
                conn.setRequestProperty("Authorization", AppSession.bearerHeader(this));
                conn.setConnectTimeout(10000);
                conn.setReadTimeout(10000);

                int code = conn.getResponseCode();
                if (code == 401) {
                    runOnUiThread(this::returnToSignIn);
                } else if (code == 200) {
                    String body = readStream(conn.getInputStream());
                    JSONObject json = new JSONObject(body);
                    int remoteVersionCode = json.getInt("versionCode");
                    String remoteVersionName = json.getString("versionName");

                    if (remoteVersionCode > currentVersionCode) {
                        runOnUiThread(() -> showUpdateButton(remoteVersionName));
                    }
                } else {
                    throw new IOException("Server returned " + code + " for " + url);
                }
            } catch (IOException | org.json.JSONException e) {
                runOnUiThread(() -> showCheckFailed("an app update", e));
            } finally {
                if (conn != null) conn.disconnect();
            }
        }).start();
    }

    @Override
    public boolean onCreateOptionsMenu(Menu menu) {
        getMenuInflater().inflate(R.menu.main_menu, menu);
        return true;
    }

    @Override
    public boolean onOptionsItemSelected(@NonNull MenuItem item) {
        if (item.getItemId() == R.id.menuSignOut) {
            signOut();
            return true;
        }
        return super.onOptionsItemSelected(item);
    }

    // Revokes this phone's token on the server (best effort - a dead network still signs
    // out locally), then back to LoginActivity.
    private void signOut() {
        new Thread(() -> {
            try {
                SyncClient.logout(this);
            } catch (IOException ignored) {}
            runOnUiThread(this::returnToSignIn);
        }).start();
    }

    // The device token is gone (Sign out, or revoked on the admin Users page, which the
    // server reports as 401) - clear it and sign in again.
    private void returnToSignIn() {
        String userName = AppSession.getUserName(this);
        AppSession.clear(this);
        startActivity(new Intent(this, LoginActivity.class)
                .putExtra("userName", userName)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TASK));
        finish();
    }

    private void showUpdateButton(String versionName) {
        Button btnUpdate = findViewById(R.id.btnUpdate);
        btnUpdate.setText("Update to version " + versionName);
        btnUpdate.setVisibility(View.VISIBLE);
        btnUpdate.setOnClickListener(v -> downloadAndInstallUpdate());
    }

    private void downloadAndInstallUpdate() {
        Toast.makeText(this, "Downloading update...", Toast.LENGTH_SHORT).show();

        new Thread(() -> {
            HttpURLConnection conn = null;
            try {
                URL url = new URL(APK_DOWNLOAD_URL);
                conn = (HttpURLConnection) url.openConnection();
                conn.setRequestMethod("GET");
                conn.setRequestProperty("Authorization", AppSession.bearerHeader(this));
                conn.setConnectTimeout(15000);
                conn.setReadTimeout(30000);

                int code = conn.getResponseCode();
                if (code != 200) {
                    runOnUiThread(() -> Toast.makeText(this, "Download failed (" + code + ").", Toast.LENGTH_LONG).show());
                    return;
                }

                File updatesDir = new File(getCacheDir(), "updates");
                updatesDir.mkdirs();
                File apkFile = new File(updatesDir, "musicapp_update.apk");

                try (InputStream in = conn.getInputStream();
                     FileOutputStream out = new FileOutputStream(apkFile)) {
                    byte[] buffer = new byte[8192];
                    int read;
                    while ((read = in.read(buffer)) != -1) {
                        out.write(buffer, 0, read);
                    }
                }

                runOnUiThread(() -> installApk(apkFile));
            } catch (IOException e) {
                runOnUiThread(() -> Toast.makeText(this, "Download failed: " + e.getMessage(), Toast.LENGTH_LONG).show());
            } finally {
                if (conn != null) conn.disconnect();
            }
        }).start();
    }

    private void installApk(File apkFile) {
        // "Install unknown apps" is a special per-app Settings toggle (Android 8+), off by
        // default - it is NOT covered by the REQUEST_INSTALL_PACKAGES manifest declaration
        // alone, and there's no runtime-permission dialog for it. Without this check the
        // system silently blocks the install and the old app (with its Update button) is
        // all that's left, which reads as "nothing happened."
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O && !getPackageManager().canRequestPackageInstalls()) {
            pendingInstallApk = apkFile;
            Toast.makeText(this, "Allow \"Install unknown apps\" for Music Player, then come back here - the install will continue automatically.", Toast.LENGTH_LONG).show();
            startActivity(new Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, Uri.parse("package:" + getPackageName())));
            return;
        }

        Uri apkUri = FileProvider.getUriForFile(this, getPackageName() + ".fileprovider", apkFile);
        Intent installIntent = new Intent(Intent.ACTION_VIEW);
        installIntent.setDataAndType(apkUri, "application/vnd.android.package-archive");
        installIntent.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
        startActivity(installIntent);
    }

    @Override
    protected void onResume() {
        super.onResume();
        // Resumes an install that was interrupted to send the user to the "Install unknown
        // apps" Settings screen - retries automatically once they've granted it and come back.
        if (pendingInstallApk != null
                && (Build.VERSION.SDK_INT < Build.VERSION_CODES.O || getPackageManager().canRequestPackageInstalls())) {
            File apkFile = pendingInstallApk;
            pendingInstallApk = null;
            installApk(apkFile);
        }
    }

    private String readStream(InputStream is) throws IOException {
        StringBuilder sb = new StringBuilder();
        try (BufferedReader reader = new BufferedReader(new InputStreamReader(is, StandardCharsets.UTF_8))) {
            String line;
            while ((line = reader.readLine()) != null) sb.append(line);
        }
        return sb.toString();
    }
}
