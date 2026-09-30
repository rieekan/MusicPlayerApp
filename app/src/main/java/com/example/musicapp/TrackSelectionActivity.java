package com.example.musicapp;

import androidx.annotation.NonNull;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.content.ContextCompat;

import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.ServiceConnection;
import android.os.Bundle;
import android.os.Handler;
import android.os.IBinder;
import android.os.Looper;
import android.view.MenuItem;
import android.view.View;
import android.view.ViewGroup;
import android.widget.BaseAdapter;
import android.widget.ImageButton;
import android.widget.ListView;
import android.widget.ProgressBar;
import android.widget.TextView;

import java.io.File;
import java.util.ArrayList;
import java.util.Arrays;

// The Album Track List. A tap on a track plays the album from that track in
// AlbumPlaybackService (1.12.0 - it used to open PlayerActivity). The now-playing bar at
// the bottom has Previous / Play-Pause / Next for this album, and the current track's row
// shows a Play/Pause button in place of its icon. Tapping the bar's title opens
// PlayerActivity on the current track.
public class TrackSelectionActivity extends AppCompatActivity {
    private static final int PROGRESS_TICK_MS = 500;

    ListView listView;
    ArrayList<File> tracks;
    String[] items;
    customAdapter adapter;
    private String albumName;
    private String albumArtist;
    private String albumKey;

    private TextView txtNowPlaying;
    private ProgressBar progressNowPlaying;
    private ImageButton btnNowPrevious, btnNowPlayPause, btnNowNext;

    private AlbumPlaybackService albumPlayback;
    private final Handler handler = new Handler(Looper.getMainLooper());
    private final Runnable progressTick = new Runnable() {
        @Override
        public void run() {
            updateProgress();
            handler.postDelayed(this, PROGRESS_TICK_MS);
        }
    };
    private final AlbumPlaybackService.StateListener albumPlaybackListener = (state, key) -> refreshPlaybackUi();
    private final ServiceConnection albumPlaybackConnection = new ServiceConnection() {
        @Override
        public void onServiceConnected(ComponentName name, IBinder service) {
            albumPlayback = ((AlbumPlaybackService.LocalBinder) service).getService();
            albumPlayback.addListener(albumPlaybackListener);
            refreshPlaybackUi();
        }

        @Override
        public void onServiceDisconnected(ComponentName name) {
            albumPlayback = null;
            refreshPlaybackUi();
        }
    };

    @Override
    public boolean onOptionsItemSelected(@NonNull MenuItem item) {
        if(item.getItemId()==android.R.id.home)
        {
            onBackPressed();
        }
        return super.onOptionsItemSelected(item);
    }

    @Override
    @SuppressWarnings("unchecked")
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_track_selection);
        listView = findViewById(R.id.listViewTracks);
        txtNowPlaying = findViewById(R.id.txtNowPlaying);
        progressNowPlaying = findViewById(R.id.progressNowPlaying);
        btnNowPrevious = findViewById(R.id.btnNowPrevious);
        btnNowPlayPause = findViewById(R.id.btnNowPlayPause);
        btnNowNext = findViewById(R.id.btnNowNext);

        Bundle bundle = getIntent().getExtras();
        tracks = (ArrayList<File>) bundle.getSerializable("tracks");
        ArrayList<String> trackTitles = bundle.getStringArrayList("trackTitles");
        albumName = bundle.getString("albumName");
        albumArtist = bundle.getString("albumArtist");
        // Same key MainActivity2 builds for this album, so both screens agree on which
        // album the service is playing.
        albumKey = AlbumQueue.keyOf(albumArtist, albumName);

        getSupportActionBar().setTitle(albumName);
        getSupportActionBar().setSubtitle(albumArtist);
        getSupportActionBar().setDisplayHomeAsUpEnabled(true);
        getSupportActionBar().setDisplayShowHomeEnabled(true);

        txtNowPlaying.setSelected(true);
        btnNowPlayPause.setOnClickListener(v -> onPlayPauseClicked());
        btnNowPrevious.setOnClickListener(v -> {
            if (isThisAlbumPlaying()) albumPlayback.previous();
        });
        btnNowNext.setOnClickListener(v -> {
            if (isThisAlbumPlaying()) albumPlayback.next();
        });
        txtNowPlaying.setOnClickListener(v -> openPlayerOnCurrentTrack());

        displayTracks(trackTitles);
        refreshPlaybackUi();
    }

    @Override
    protected void onStart() {
        super.onStart();
        bindService(new Intent(this, AlbumPlaybackService.class), albumPlaybackConnection, Context.BIND_AUTO_CREATE);
        handler.post(progressTick);
    }

    @Override
    protected void onStop() {
        handler.removeCallbacks(progressTick);
        if (albumPlayback != null) {
            albumPlayback.removeListener(albumPlaybackListener);
            albumPlayback = null;
        }
        unbindService(albumPlaybackConnection);
        super.onStop();
    }

    // Row text is the ID3 title from MainActivity2's scan (same list the album service
    // shows in its notification), falling back to the filename.
    void displayTracks(ArrayList<String> trackTitles)
    {
        items = new String[tracks.size()];
        for(int i=0;i<tracks.size();i++)
        {
            String title = (trackTitles != null && i < trackTitles.size()) ? trackTitles.get(i) : null;
            items[i] = title != null
                    ? title
                    : tracks.get(i).getName().replace(".mp3","").replace(".wav","");
        }

        adapter = new customAdapter();
        listView.setAdapter(adapter);
        listView.setOnItemClickListener((adapterView, view, i, l) -> playFrom(i));
    }

    private boolean isThisAlbumPlaying() {
        return albumPlayback != null && albumPlayback.isPlayingAlbum(albumKey);
    }

    private void playFrom(int index) {
        if (albumPlayback == null) return;
        // Started (not only bound) so playback outlives this screen's binding.
        startService(new Intent(this, AlbumPlaybackService.class));
        albumPlayback.playAlbumFrom(albumKey, albumName, albumArtist, tracks, Arrays.asList(items), index);
    }

    private void onPlayPauseClicked() {
        if (isThisAlbumPlaying()) {
            albumPlayback.toggle();
        } else {
            playFrom(0);
        }
    }

    private void openPlayerOnCurrentTrack() {
        if (!isThisAlbumPlaying()) return;
        int index = albumPlayback.getCurrentIndex();
        if (index < 0 || index >= tracks.size()) return;
        // PlayerActivity pauses the album service itself (AlbumPlaybackService.pauseIfPlaying).
        startActivity(new Intent(getApplicationContext(), PlayerActivity.class)
                .putExtra("songs", tracks)
                .putExtra("songname", items[index])
                .putExtra("pos", index));
    }

    private void refreshPlaybackUi() {
        if (adapter != null) adapter.notifyDataSetChanged();

        boolean mine = isThisAlbumPlaying();
        boolean playing = mine && albumPlayback.getState() == AlbumPlaybackService.State.PLAYING;
        txtNowPlaying.setText(mine ? albumPlayback.getCurrentTitle() : "Play album");
        btnNowPlayPause.setImageResource(playing ? R.drawable.ic_album_pause : R.drawable.ic_album_play);
        btnNowPlayPause.setContentDescription(playing ? "Pause" : "Play");
        btnNowPrevious.setEnabled(mine);
        btnNowNext.setEnabled(mine);
        btnNowPrevious.setAlpha(mine ? 1f : 0.4f);
        btnNowNext.setAlpha(mine ? 1f : 0.4f);
        updateProgress();
    }

    private void updateProgress() {
        if (!isThisAlbumPlaying()) {
            progressNowPlaying.setMax(1);
            progressNowPlaying.setProgress(0);
            return;
        }
        int duration = albumPlayback.getDuration();
        progressNowPlaying.setMax(Math.max(duration, 1));
        progressNowPlaying.setProgress(Math.min(albumPlayback.getCurrentPosition(), duration));
    }

    class customAdapter extends BaseAdapter
    {
        @Override
        public int getCount() {
            return items.length;
        }

        @Override
        public Object getItem(int i) {
            return null;
        }

        @Override
        public long getItemId(int i) {
            return 0;
        }

        @Override
        public View getView(int i, View view, ViewGroup viewGroup) {
            View myView = getLayoutInflater().inflate(R.layout.list_item, null);
            TextView textsong = myView.findViewById(R.id.txtsongname);
            ImageButton imgSong = myView.findViewById(R.id.imgsong);
            textsong.setSelected(true);
            textsong.setText(items[i]);

            boolean current = isThisAlbumPlaying() && albumPlayback.getCurrentIndex() == i;
            if (current) {
                boolean playing = albumPlayback.getState() == AlbumPlaybackService.State.PLAYING;
                imgSong.setImageResource(playing ? R.drawable.ic_album_pause : R.drawable.ic_album_play);
                imgSong.setContentDescription(playing ? "Pause" : "Play");
                imgSong.setOnClickListener(v -> {
                    if (albumPlayback != null) albumPlayback.toggle();
                });
                // Electric blue marks the current track - the same "ON" color as Loop.
                textsong.setTextColor(ContextCompat.getColor(TrackSelectionActivity.this, R.color.electric_blue));
            } else {
                imgSong.setImageResource(R.mipmap.ic_launcher);
                imgSong.setContentDescription("Play from this track");
                imgSong.setOnClickListener(v -> playFrom(i));
            }

            return myView;
        }
    }
}
