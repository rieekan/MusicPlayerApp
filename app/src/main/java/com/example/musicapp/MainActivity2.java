package com.example.musicapp;

import androidx.appcompat.app.AppCompatActivity;

import android.Manifest;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.media.MediaMetadataRetriever;
import android.os.Bundle;
import android.os.Environment;
import android.view.View;
import android.view.ViewGroup;
import android.widget.AdapterView;
import android.widget.BaseAdapter;
import android.widget.GridView;
import android.widget.ImageView;
import android.widget.TextView;

import com.karumi.dexter.Dexter;
import com.karumi.dexter.PermissionToken;
import com.karumi.dexter.listener.PermissionDeniedResponse;
import com.karumi.dexter.listener.PermissionGrantedResponse;
import com.karumi.dexter.listener.PermissionRequest;
import com.karumi.dexter.listener.single.PermissionListener;

import java.io.File;
import java.util.ArrayList;
import java.util.LinkedHashMap;

public class MainActivity2 extends AppCompatActivity {
    GridView gridView;
    ArrayList<Album> albums;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_main2);
        gridView = findViewById(R.id.gridAlbums);

        try {
            android.content.pm.PackageInfo pInfo = getPackageManager().getPackageInfo(getPackageName(), 0);
            String title = "Music App v" + pInfo.versionName + " (" + pInfo.versionCode + ")";
            getSupportActionBar().setTitle(title);
        } catch (PackageManager.NameNotFoundException ignored) {}

        runtimePermission();
    }

    public void runtimePermission()
    {
        Dexter.withContext(this).withPermission(Manifest.permission.READ_EXTERNAL_STORAGE)
            .withListener(new PermissionListener() {
                @Override
                public void onPermissionGranted(PermissionGrantedResponse permissionGrantedResponse) {
                    displayAlbums();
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

    void displayAlbums()
    {
        File musicFolder = new File(Environment.getExternalStorageDirectory(), "MusicPlayerApp");
        ArrayList<File> mySongs = findSong(musicFolder);
        albums = buildAlbums(mySongs);

        albumAdapter albumAdapter = new albumAdapter();
        gridView.setAdapter(albumAdapter);
        gridView.setOnItemClickListener(new AdapterView.OnItemClickListener() {
            @Override
            public void onItemClick(AdapterView<?> adapterView, View view, int i, long l) {
                Album album = albums.get(i);
                startActivity(new Intent(getApplicationContext(), TrackSelectionActivity.class)
                        .putExtra("tracks", album.tracks)
                        .putExtra("albumName", album.name)
                        .putExtra("albumArtist", album.artist));
            }
        });
    }

    // Groups the flat file scan into albums using embedded ID3 tags, falling back to the
    // containing folder name when a file has no album tag (e.g. an untagged rip organized by folder).
    private ArrayList<Album> buildAlbums(ArrayList<File> songs) {
        LinkedHashMap<String, Album> byName = new LinkedHashMap<>();
        MediaMetadataRetriever retriever = new MediaMetadataRetriever();

        for (File song : songs) {
            String albumName = null;
            String artistName = null;
            byte[] art = null;
            try {
                retriever.setDataSource(song.getAbsolutePath());
                albumName = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_ALBUM);
                artistName = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_ARTIST);
                art = retriever.getEmbeddedPicture();
            } catch (Exception ignored) {}

            if (albumName == null || albumName.trim().isEmpty()) {
                albumName = (song.getParentFile() != null) ? song.getParentFile().getName() : "Unknown Album";
            }
            if (artistName == null || artistName.trim().isEmpty()) {
                artistName = "Unknown Artist";
            }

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
        }

        retriever.release();
        return new ArrayList<>(byName.values());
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
                imgArt.setImageResource(R.drawable.ic_baseline_library_music_24);
            }

            return myView;
        }
    }
}
