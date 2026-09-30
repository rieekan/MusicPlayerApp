package com.example.musicapp;

import android.content.Intent;

import androidx.annotation.NonNull;
import androidx.appcompat.app.AppCompatActivity;

import android.os.Bundle;
import android.view.MenuItem;
import android.view.View;
import android.view.ViewGroup;
import android.widget.BaseAdapter;
import android.widget.ImageButton;
import android.widget.ListView;
import android.widget.TextView;
import android.widget.Toast;

import java.io.File;
import java.io.IOException;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.Set;

// Lists the tracks MainActivity2's "Download new music?" banner found on the server but not
// locally, newest first (already sorted before this Activity is launched), one down-arrow
// download button per row.
public class NewMusicActivity extends AppCompatActivity {
    ListView listView;
    ArrayList<RemoteTrack> newTracks;
    // Indices already downloaded (or in progress) this Activity instance, so re-tapping a
    // finished row's button is a no-op instead of a redundant re-download.
    Set<Integer> downloaded = new HashSet<>();

    @Override
    public boolean onOptionsItemSelected(@NonNull MenuItem item) {
        if (item.getItemId() == android.R.id.home) {
            onBackPressed();
        }
        return super.onOptionsItemSelected(item);
    }

    @Override
    @SuppressWarnings("unchecked")
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_new_music);
        listView = findViewById(R.id.listViewNewTracks);

        newTracks = (ArrayList<RemoteTrack>) getIntent().getSerializableExtra("newTracks");
        if (newTracks == null) newTracks = new ArrayList<>();

        getSupportActionBar().setTitle("New Music");
        getSupportActionBar().setSubtitle(newTracks.size() + " track(s)");
        getSupportActionBar().setDisplayHomeAsUpEnabled(true);
        getSupportActionBar().setDisplayShowHomeEnabled(true);

        listView.setAdapter(new NewTrackAdapter());
    }

    // Same invalid-filename-character set MediaFileNaming.Sanitize (BLPC.MediaManager.Core)
    // guards against server-side - matters more here since external SD cards are often
    // FAT-formatted (stricter than ext4), unlike the Linux media server.
    private String sanitize(String name) {
        return name.replaceAll("[\\\\/:*?\"<>|]", "-");
    }

    private void downloadTrack(int position, ImageButton button) {
        if (downloaded.contains(position)) return;

        RemoteTrack track = newTracks.get(position);
        File destFile = new File(
                new File(new File(getExternalFilesDir(null), sanitize(track.artist)), sanitize(track.albumOrDefault())),
                sanitize(track.title) + ".mp3");

        button.setEnabled(false);
        new Thread(() -> {
            try {
                SyncClient.downloadTrack(this, track, destFile);
                downloaded.add(position);
                runOnUiThread(() -> {
                    button.setImageResource(android.R.drawable.checkbox_on_background);
                    Toast.makeText(this, "Downloaded \"" + track.title + "\"", Toast.LENGTH_SHORT).show();
                });
            } catch (SignedOutException e) {
                // Token revoked - sign in again (same as MainActivity2).
                runOnUiThread(() -> {
                    String userName = AppSession.getUserName(this);
                    AppSession.clear(this);
                    startActivity(new Intent(this, LoginActivity.class)
                            .putExtra("userName", userName)
                            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TASK));
                    finish();
                });
            } catch (IOException e) {
                runOnUiThread(() -> {
                    button.setEnabled(true);
                    Toast.makeText(this, "Download failed: " + e.getMessage(), Toast.LENGTH_LONG).show();
                });
            }
        }).start();
    }

    class NewTrackAdapter extends BaseAdapter {
        @Override
        public int getCount() {
            return newTracks.size();
        }

        @Override
        public Object getItem(int i) {
            return newTracks.get(i);
        }

        @Override
        public long getItemId(int i) {
            return i;
        }

        @Override
        public View getView(int i, View view, ViewGroup viewGroup) {
            View myView = getLayoutInflater().inflate(R.layout.list_item_new_track, null);
            TextView txtTitle = myView.findViewById(R.id.txtNewTrackTitle);
            TextView txtArtistAlbum = myView.findViewById(R.id.txtNewTrackArtistAlbum);
            ImageButton btnDownload = myView.findViewById(R.id.btnDownloadTrack);

            RemoteTrack track = newTracks.get(i);
            txtTitle.setText(track.title);
            txtArtistAlbum.setText(track.artist + " - " + track.albumOrDefault());

            boolean isDownloaded = downloaded.contains(i);
            btnDownload.setEnabled(!isDownloaded);
            btnDownload.setImageResource(isDownloaded
                    ? android.R.drawable.checkbox_on_background
                    : android.R.drawable.stat_sys_download);
            btnDownload.setOnClickListener(v -> downloadTrack(i, btnDownload));

            return myView;
        }
    }
}
