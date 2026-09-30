package com.example.musicapp;

import androidx.annotation.NonNull;
import androidx.appcompat.app.AppCompatActivity;

import android.content.Intent;
import android.graphics.PorterDuff;
import android.media.AudioAttributes;
import android.media.AudioFocusRequest;
import android.media.AudioManager;
import android.media.MediaPlayer;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.view.MenuItem;
import android.view.View;
import android.widget.ImageButton;
import android.widget.SeekBar;
import android.widget.TextView;

import androidx.core.content.ContextCompat;

import java.io.File;
import java.util.List;

public class PlayerActivity extends AppCompatActivity {
    ImageButton btnplay, btnnext, btnprev, btnloop;
    TextView txtsname, txtsstart, txtstop;
    SeekBar seekmusic;
    String sname;
    public static final String EXTRA_NAME = "song_name";
    static MediaPlayer mediaPlayer;
    int position;
    List<File> mySongs;
    boolean isLooping = false;

    private AudioManager audioManager;
    private AudioFocusRequest audioFocusRequest;
    private boolean resumeOnFocusGain = false;
    private Handler handler;
    private Runnable pendingFocusLossPause;
    private static final int FOCUS_LOSS_DEBOUNCE_MS = 400; // short system chimes (e.g. charge-complete tone) shouldn't pause playback

    private final AudioManager.OnAudioFocusChangeListener focusChangeListener =
        new AudioManager.OnAudioFocusChangeListener() {
            @Override
            public void onAudioFocusChange(int focusChange) {
                switch (focusChange) {
                    case AudioManager.AUDIOFOCUS_GAIN:
                        if (pendingFocusLossPause != null) {
                            // Focus loss didn't outlast the debounce window — never actually paused, nothing to resume
                            handler.removeCallbacks(pendingFocusLossPause);
                            pendingFocusLossPause = null;
                        }
                        if (resumeOnFocusGain && mediaPlayer != null && !mediaPlayer.isPlaying()) {
                            mediaPlayer.start();
                            btnplay.setImageResource(R.drawable.pause);
                        }
                        resumeOnFocusGain = false;
                        break;
                    case AudioManager.AUDIOFOCUS_LOSS:
                    case AudioManager.AUDIOFOCUS_LOSS_TRANSIENT:
                        if (mediaPlayer != null && mediaPlayer.isPlaying() && pendingFocusLossPause == null) {
                            pendingFocusLossPause = new Runnable() {
                                @Override
                                public void run() {
                                    pendingFocusLossPause = null;
                                    if (mediaPlayer != null && mediaPlayer.isPlaying()) {
                                        resumeOnFocusGain = true;
                                        mediaPlayer.pause();
                                        btnplay.setImageResource(R.drawable.play);
                                    }
                                }
                            };
                            handler.postDelayed(pendingFocusLossPause, FOCUS_LOSS_DEBOUNCE_MS);
                        }
                        break;
                    case AudioManager.AUDIOFOCUS_LOSS_TRANSIENT_CAN_DUCK:
                        // White noise can duck — system handles volume reduction automatically
                        break;
                }
            }
        };

    private void requestAudioFocus() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            AudioAttributes attrs = new AudioAttributes.Builder()
                .setUsage(AudioAttributes.USAGE_MEDIA)
                .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
                .build();
            audioFocusRequest = new AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN)
                .setAudioAttributes(attrs)
                .setOnAudioFocusChangeListener(focusChangeListener)
                .build();
            audioManager.requestAudioFocus(audioFocusRequest);
        } else {
            //noinspection deprecation
            audioManager.requestAudioFocus(focusChangeListener, AudioManager.STREAM_MUSIC, AudioManager.AUDIOFOCUS_GAIN);
        }
    }

    private void abandonAudioFocus() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O && audioFocusRequest != null) {
            audioManager.abandonAudioFocusRequest(audioFocusRequest);
            audioFocusRequest = null;
        } else {
            //noinspection deprecation
            audioManager.abandonAudioFocus(focusChangeListener);
        }
    }

    @Override
    public boolean onOptionsItemSelected(@NonNull MenuItem item) {
        if(item.getItemId()==android.R.id.home)
        {
            onBackPressed();
        }
        return super.onOptionsItemSelected(item);
    }

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_player);

        getSupportActionBar().setTitle("Now Playing");
        getSupportActionBar().setDisplayHomeAsUpEnabled(true);
        getSupportActionBar().setDisplayShowHomeEnabled(true);

        btnprev=findViewById(R.id.btnprev);
        btnnext=findViewById(R.id.btnnext);
        btnplay=findViewById(R.id.btnplay);
        btnloop=findViewById(R.id.btnloop);
        txtsname=findViewById(R.id.txtsn);
        txtsstart=findViewById(R.id.txtsstart);
        txtstop=findViewById(R.id.txtsstop);
        seekmusic=findViewById(R.id.seekbar);

        audioManager = (AudioManager) getSystemService(AUDIO_SERVICE);

        // Playing a single track pauses the album grid's Play button playback, so the two
        // never play over each other.
        AlbumPlaybackService.pauseIfPlaying();

        if(mediaPlayer != null)
        {
            mediaPlayer.stop();
            mediaPlayer.release();
        }

        Intent i = getIntent();
        Bundle bundle = i.getExtras();

        mySongs = (List) bundle.getParcelableArrayList("songs");
        String songName = i.getStringExtra("songname");
        position = bundle.getInt("pos",0);
        txtsname.setSelected(true);
        Uri uri= Uri.parse(mySongs.get(position).toString());
        sname = mySongs.get(position).getName();
        txtsname.setText(sname);

        handler = new Handler();

        mediaPlayer = MediaPlayer.create(getApplicationContext(), uri);
        mediaPlayer.setLooping(isLooping);
        attachCompletionListener();
        updateLoopButtonTint();
        requestAudioFocus();
        mediaPlayer.start();

        final int seekbarDelay = 249;

        seekmusic.setMax(mediaPlayer.getDuration());
        handler.postDelayed(new Runnable() {
            @Override
            public void run() {
                if (mediaPlayer.isPlaying()) {
                    seekmusic.setProgress(Math.min(mediaPlayer.getCurrentPosition(), mediaPlayer.getDuration()));
                }
                handler.postDelayed(this, seekbarDelay);
            }
        }, seekbarDelay);

        seekmusic.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override
            public void onProgressChanged(SeekBar seekBar, int i, boolean b) {

            }

            @Override
            public void onStartTrackingTouch(SeekBar seekBar) {

            }

            @Override
            public void onStopTrackingTouch(SeekBar seekBar) {
                mediaPlayer.seekTo(seekBar.getProgress());
            }
        });

        String endTime=createTime(mediaPlayer.getDuration());
        txtstop.setText(endTime);

        final int delay=1000;

        handler.postDelayed(new Runnable() {
            @Override
            public void run() {
                if (mediaPlayer.isPlaying()) {
                    String currentTime=createTime(Math.min(mediaPlayer.getCurrentPosition(), mediaPlayer.getDuration()));
                    txtsstart.setText(currentTime);
                }
                handler.postDelayed(this, delay);
            }
        }, delay);

        btnplay.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View view) {
                if(mediaPlayer.isPlaying())
                {
                    btnplay.setImageResource(R.drawable.play);
                    mediaPlayer.pause();
                    resumeOnFocusGain = false; // user explicitly paused — don't auto-resume
                }
                else
                {
                    btnplay.setImageResource(R.drawable.pause);
                    mediaPlayer.start();
                }
            }
        });

        btnnext.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View view) {
                mediaPlayer.stop();
                mediaPlayer.release();
                position=((position+1)%mySongs.size());
                Uri u=Uri.parse(mySongs.get(position).toString());
                mediaPlayer=MediaPlayer.create(getApplicationContext(), u);
                mediaPlayer.setLooping(isLooping);
                attachCompletionListener();
                sname=mySongs.get(position).getName();
                txtsname.setText(sname);
                seekmusic.setMax(mediaPlayer.getDuration());
                txtstop.setText(createTime(mediaPlayer.getDuration()));
                mediaPlayer.start();
                btnplay.setImageResource(R.drawable.pause);
            }
        });

        btnprev.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View view) {
                mediaPlayer.stop();
                mediaPlayer.release();
                position=((position-1)<0)?(mySongs.size()-1):(position-1);
                Uri u=Uri.parse(mySongs.get(position).toString());
                mediaPlayer=MediaPlayer.create(getApplicationContext(), u);
                mediaPlayer.setLooping(isLooping);
                attachCompletionListener();
                sname=mySongs.get(position).getName();
                txtsname.setText(sname);
                seekmusic.setMax(mediaPlayer.getDuration());
                txtstop.setText(createTime(mediaPlayer.getDuration()));
                mediaPlayer.start();
                btnplay.setImageResource(R.drawable.pause);
            }
        });

        btnloop.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View view) {
                isLooping = !isLooping;
                mediaPlayer.setLooping(isLooping);
                updateLoopButtonTint();
            }
        });
    }

    private void attachCompletionListener() {
        mediaPlayer.setOnCompletionListener(new MediaPlayer.OnCompletionListener() {
            @Override
            public void onCompletion(MediaPlayer mp) {
                // Looping tracks never fire onCompletion, so this only runs when playback has actually stopped
                btnplay.setImageResource(R.drawable.play);
                seekmusic.setProgress(mp.getDuration());
                txtsstart.setText(createTime(mp.getDuration()));
            }
        });
    }

    private void updateLoopButtonTint() {
        int color = ContextCompat.getColor(this, isLooping ? R.color.electric_blue : R.color.medium_feldgrau);
        btnloop.setColorFilter(color, PorterDuff.Mode.SRC_IN);
    }

    @Override
    protected void onDestroy() {
        super.onDestroy();
        if (handler != null) handler.removeCallbacksAndMessages(null);
        abandonAudioFocus();
        if (mediaPlayer != null) {
            mediaPlayer.stop();
            mediaPlayer.release();
            mediaPlayer = null;
        }
    }

    public String createTime(int duration)
    {
        int totalSeconds = duration / 1000;
        int hours   = totalSeconds / 3600;
        int minutes = (totalSeconds % 3600) / 60;
        int seconds = totalSeconds % 60;
        return String.format("%02d:%02d:%02d", hours, minutes, seconds);
    }
}
