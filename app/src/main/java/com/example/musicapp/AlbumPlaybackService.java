package com.example.musicapp;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.app.Service;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.media.AudioAttributes;
import android.media.AudioFocusRequest;
import android.media.AudioManager;
import android.media.MediaPlayer;
import android.net.Uri;
import android.os.Binder;
import android.os.Build;
import android.os.Handler;
import android.os.IBinder;
import android.os.Looper;
import android.support.v4.media.MediaMetadataCompat;
import android.support.v4.media.session.MediaSessionCompat;
import android.support.v4.media.session.PlaybackStateCompat;

import androidx.core.app.NotificationCompat;

import java.io.File;
import java.util.ArrayList;
import java.util.List;

// Plays one album from the album grid's Play button or the Album Track List. A foreground
// service (not PlayerActivity's own MediaPlayer) so playback keeps going with the screen
// off or the app in the background. Controls: Play/Pause, Next, Previous (restarts the
// track after 3 seconds in, else goes back one) and Stop - from the app's screens, the
// notification, and (via the MediaSession) the lock screen, quick settings and
// Bluetooth/earbud buttons. MainActivity2 and TrackSelectionActivity bind to it for state.
public class AlbumPlaybackService extends Service {

    public enum State { IDLE, PLAYING, PAUSED }

    public interface StateListener {
        // Also fires on every track change, so a screen can follow the current track.
        void onStateChanged(State state, String albumKey);
    }

    public class LocalBinder extends Binder {
        public AlbumPlaybackService getService() {
            return AlbumPlaybackService.this;
        }
    }

    static final String ACTION_TOGGLE = "com.example.musicapp.album.TOGGLE";
    static final String ACTION_NEXT = "com.example.musicapp.album.NEXT";
    static final String ACTION_PREVIOUS = "com.example.musicapp.album.PREVIOUS";
    static final String ACTION_STOP = "com.example.musicapp.album.STOP";

    private static final String CHANNEL_ID = "album_playback";
    private static final int NOTIFICATION_ID = 1;
    private static final int FOCUS_LOSS_DEBOUNCE_MS = 400; // same as PlayerActivity - short system chimes shouldn't pause playback
    private static final int RESTART_THRESHOLD_MS = 3000;  // Previous within this: go back a track; after it: restart the track

    // Same-process handle so PlayerActivity can pause album playback without binding.
    private static AlbumPlaybackService instance;

    private final IBinder binder = new LocalBinder();
    private final List<StateListener> listeners = new ArrayList<>();
    private final Handler handler = new Handler(Looper.getMainLooper());

    private MediaPlayer mediaPlayer;
    private AlbumQueue queue;
    private String albumName;
    private String albumArtist;
    private State state = State.IDLE;

    private MediaSessionCompat mediaSession;

    private AudioManager audioManager;
    private AudioFocusRequest audioFocusRequest;
    private boolean resumeOnFocusGain = false;
    private Runnable pendingFocusLossPause;

    private final AudioManager.OnAudioFocusChangeListener focusChangeListener = focusChange -> {
        switch (focusChange) {
            case AudioManager.AUDIOFOCUS_GAIN:
                if (pendingFocusLossPause != null) {
                    handler.removeCallbacks(pendingFocusLossPause);
                    pendingFocusLossPause = null;
                }
                if (resumeOnFocusGain && state == State.PAUSED) {
                    resume();
                }
                resumeOnFocusGain = false;
                break;
            case AudioManager.AUDIOFOCUS_LOSS:
            case AudioManager.AUDIOFOCUS_LOSS_TRANSIENT:
                if (state == State.PLAYING && pendingFocusLossPause == null) {
                    pendingFocusLossPause = () -> {
                        pendingFocusLossPause = null;
                        if (state == State.PLAYING) {
                            pause();
                            resumeOnFocusGain = true;
                        }
                    };
                    handler.postDelayed(pendingFocusLossPause, FOCUS_LOSS_DEBOUNCE_MS);
                }
                break;
            case AudioManager.AUDIOFOCUS_LOSS_TRANSIENT_CAN_DUCK:
                // Same as PlayerActivity - the system ducks the volume, playback continues
                break;
        }
    };

    // Headphones unplugged or Bluetooth disconnected - pause instead of suddenly playing
    // out of the phone's speaker.
    private final BroadcastReceiver becomingNoisyReceiver = new BroadcastReceiver() {
        @Override
        public void onReceive(Context context, Intent intent) {
            pause();
        }
    };
    private boolean noisyReceiverRegistered = false;

    public static void pauseIfPlaying() {
        if (instance != null && instance.state == State.PLAYING) {
            instance.pause();
        }
    }

    @Override
    public void onCreate() {
        super.onCreate();
        instance = this;
        audioManager = (AudioManager) getSystemService(AUDIO_SERVICE);
        createNotificationChannel();

        mediaSession = new MediaSessionCompat(this, "AlbumPlayback");
        mediaSession.setCallback(new MediaSessionCompat.Callback() {
            @Override public void onPlay() {
                if (state == State.PAUSED) resume();
            }
            @Override public void onPause() { pause(); }
            @Override public void onSkipToNext() { next(); }
            @Override public void onSkipToPrevious() { previous(); }
            @Override public void onStop() { stop(); }
            @Override public void onSeekTo(long pos) {
                if (mediaPlayer != null && state != State.IDLE) {
                    mediaPlayer.seekTo((int) pos);
                    updateSession();
                }
            }
        });
        updateSession();
    }

    @Override
    public IBinder onBind(Intent intent) {
        return binder;
    }

    @Override
    public int onStartCommand(Intent intent, int flags, int startId) {
        String action = intent != null ? intent.getAction() : null;
        if (ACTION_TOGGLE.equals(action)) {
            toggle();
        } else if (ACTION_NEXT.equals(action)) {
            next();
        } else if (ACTION_PREVIOUS.equals(action)) {
            previous();
        } else if (ACTION_STOP.equals(action)) {
            stop();
        }
        // A restart after the system kills the service has no album to resume - stay dead.
        return START_NOT_STICKY;
    }

    @Override
    public void onDestroy() {
        releasePlayer();
        abandonAudioFocus();
        unregisterNoisyReceiver();
        handler.removeCallbacksAndMessages(null);
        mediaSession.setActive(false);
        mediaSession.release();
        if (instance == this) instance = null;
        super.onDestroy();
    }

    public void addListener(StateListener listener) {
        listeners.add(listener);
    }

    public void removeListener(StateListener listener) {
        listeners.remove(listener);
    }

    public State getState() {
        return state;
    }

    public String getAlbumKey() {
        return queue != null ? queue.getAlbumKey() : null;
    }

    public boolean isPlayingAlbum(String albumKey) {
        return state != State.IDLE && queue != null && queue.isFor(albumKey);
    }

    public int getCurrentIndex() {
        return queue != null ? queue.getIndex() : -1;
    }

    public String getCurrentTitle() {
        return queue != null ? queue.currentTitle() : null;
    }

    public File getCurrentTrack() {
        return queue != null ? queue.current() : null;
    }

    public int getCurrentPosition() {
        return mediaPlayer != null && state != State.IDLE ? mediaPlayer.getCurrentPosition() : 0;
    }

    public int getDuration() {
        return mediaPlayer != null && state != State.IDLE ? mediaPlayer.getDuration() : 0;
    }

    // Starts the album from track 1. The caller also startService()s this service first,
    // so it outlives the screen's binding.
    public void playAlbum(String albumKey, String name, String artist, List<File> tracks, List<String> titles) {
        playAlbumFrom(albumKey, name, artist, tracks, titles, 0);
    }

    // Starts the album from any track - a tap on a row in the Album Track List.
    public void playAlbumFrom(String albumKey, String name, String artist, List<File> tracks, List<String> titles, int index) {
        releasePlayer();
        queue = new AlbumQueue(albumKey, tracks, titles);
        queue.jumpTo(index);
        albumName = name;
        albumArtist = artist;
        requestAudioFocus();
        mediaSession.setActive(true);
        playCurrentOrAdvance();
    }

    public void toggle() {
        if (state == State.PLAYING) {
            pause();
        } else if (state == State.PAUSED) {
            resume();
        }
    }

    public void pause() {
        if (state != State.PLAYING || mediaPlayer == null) return;
        mediaPlayer.pause();
        resumeOnFocusGain = false; // an explicit pause - focus regain shouldn't override it
        unregisterNoisyReceiver();
        setState(State.PAUSED);
        // Stays a foreground service while paused, so a later Play from the notification,
        // lock screen or a headset button never has to start one from the background
        // (not allowed on Android 12+). Stop ends it.
        showNotification();
    }

    public void resume() {
        if (state != State.PAUSED || mediaPlayer == null) return;
        requestAudioFocus();
        mediaPlayer.start();
        registerNoisyReceiver();
        setState(State.PLAYING);
        showNotification();
    }

    public void next() {
        if (state == State.IDLE || queue == null) return;
        releasePlayer();
        if (queue.advance()) {
            playCurrentOrAdvance();
        } else {
            stop();
        }
    }

    // Modern-player Previous: more than 3 seconds into the track restarts it; within the
    // first 3 seconds goes back a track, so a quick double tap steps back. Track 1 always
    // restarts.
    public void previous() {
        if (state == State.IDLE || queue == null || mediaPlayer == null) return;
        if (mediaPlayer.getCurrentPosition() > RESTART_THRESHOLD_MS || !queue.previous()) {
            mediaPlayer.seekTo(0);
            if (state == State.PAUSED) resume();
            else setState(State.PLAYING);
            showNotification();
            return;
        }
        releasePlayer();
        playCurrentOrAdvance();
    }

    public void stop() {
        releasePlayer();
        abandonAudioFocus();
        unregisterNoisyReceiver();
        queue = null;
        albumName = null;
        albumArtist = null;
        setState(State.IDLE);
        mediaSession.setActive(false);
        stopForeground(true);
        stopSelf();
    }

    // Plays the queue's current track; a file MediaPlayer can't open is skipped rather than
    // stopping the whole album.
    private void playCurrentOrAdvance() {
        while (queue != null && queue.current() != null) {
            MediaPlayer player = MediaPlayer.create(getApplicationContext(), Uri.fromFile(queue.current()));
            if (player != null) {
                mediaPlayer = player;
                mediaPlayer.setOnCompletionListener(mp -> onTrackCompleted());
                mediaPlayer.start();
                registerNoisyReceiver();
                setState(State.PLAYING);
                showNotification();
                return;
            }
            queue.advance();
        }
        stop();
    }

    private void onTrackCompleted() {
        releasePlayer();
        if (queue != null && queue.advance()) {
            playCurrentOrAdvance();
        } else {
            stop();
        }
    }

    private void releasePlayer() {
        if (mediaPlayer != null) {
            mediaPlayer.setOnCompletionListener(null);
            mediaPlayer.stop();
            mediaPlayer.release();
            mediaPlayer = null;
        }
    }

    private void setState(State newState) {
        state = newState;
        updateSession();
        String key = getAlbumKey();
        for (StateListener listener : new ArrayList<>(listeners)) {
            listener.onStateChanged(state, key);
        }
    }

    private void updateSession() {
        int sessionState = state == State.PLAYING ? PlaybackStateCompat.STATE_PLAYING
            : state == State.PAUSED ? PlaybackStateCompat.STATE_PAUSED
            : PlaybackStateCompat.STATE_STOPPED;
        mediaSession.setPlaybackState(new PlaybackStateCompat.Builder()
            .setActions(PlaybackStateCompat.ACTION_PLAY | PlaybackStateCompat.ACTION_PAUSE
                | PlaybackStateCompat.ACTION_PLAY_PAUSE | PlaybackStateCompat.ACTION_SKIP_TO_NEXT
                | PlaybackStateCompat.ACTION_SKIP_TO_PREVIOUS | PlaybackStateCompat.ACTION_STOP
                | PlaybackStateCompat.ACTION_SEEK_TO)
            .setState(sessionState, getCurrentPosition(), state == State.PLAYING ? 1f : 0f)
            .build());

        if (queue != null) {
            mediaSession.setMetadata(new MediaMetadataCompat.Builder()
                .putString(MediaMetadataCompat.METADATA_KEY_TITLE, queue.currentTitle())
                .putString(MediaMetadataCompat.METADATA_KEY_ALBUM, albumName)
                .putString(MediaMetadataCompat.METADATA_KEY_ARTIST, albumArtist)
                .putLong(MediaMetadataCompat.METADATA_KEY_DURATION, getDuration())
                .build());
        }
    }

    private void registerNoisyReceiver() {
        if (!noisyReceiverRegistered) {
            registerReceiver(becomingNoisyReceiver, new IntentFilter(AudioManager.ACTION_AUDIO_BECOMING_NOISY));
            noisyReceiverRegistered = true;
        }
    }

    private void unregisterNoisyReceiver() {
        if (noisyReceiverRegistered) {
            unregisterReceiver(becomingNoisyReceiver);
            noisyReceiverRegistered = false;
        }
    }

    private void requestAudioFocus() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            if (audioFocusRequest == null) {
                AudioAttributes attrs = new AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_MEDIA)
                    .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
                    .build();
                audioFocusRequest = new AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN)
                    .setAudioAttributes(attrs)
                    .setOnAudioFocusChangeListener(focusChangeListener)
                    .build();
            }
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

    private void createNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            NotificationChannel channel = new NotificationChannel(CHANNEL_ID, "Album playback", NotificationManager.IMPORTANCE_LOW);
            getSystemService(NotificationManager.class).createNotificationChannel(channel);
        }
    }

    // Always through startForeground: the first call makes this a foreground service (only
    // ever from a screen the User is looking at), every later call just updates the
    // notification.
    private void showNotification() {
        startForeground(NOTIFICATION_ID, buildNotification());
    }

    private Notification buildNotification() {
        boolean playing = state == State.PLAYING;
        return new NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_album_play)
            .setContentTitle(queue != null ? queue.currentTitle() : null)
            .setContentText(albumName)
            .setSubText(albumArtist)
            .setContentIntent(activityIntent())
            .setDeleteIntent(serviceIntent(ACTION_STOP, 4))
            .setOngoing(playing)
            .setOnlyAlertOnce(true)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .addAction(R.drawable.ic_album_previous, "Previous", serviceIntent(ACTION_PREVIOUS, 1))
            .addAction(playing ? R.drawable.ic_album_pause : R.drawable.ic_album_play,
                playing ? "Pause" : "Play", serviceIntent(ACTION_TOGGLE, 2))
            .addAction(R.drawable.ic_album_next, "Next", serviceIntent(ACTION_NEXT, 3))
            .addAction(R.drawable.ic_album_stop, "Stop", serviceIntent(ACTION_STOP, 5))
            .setStyle(new androidx.media.app.NotificationCompat.MediaStyle()
                .setMediaSession(mediaSession.getSessionToken())
                .setShowActionsInCompactView(0, 1, 2))
            .build();
    }

    private PendingIntent serviceIntent(String action, int requestCode) {
        Intent intent = new Intent(this, AlbumPlaybackService.class).setAction(action);
        return PendingIntent.getService(this, requestCode, intent, pendingIntentFlags());
    }

    private PendingIntent activityIntent() {
        Intent intent = new Intent(this, MainActivity2.class)
            .setFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP | Intent.FLAG_ACTIVITY_CLEAR_TOP);
        return PendingIntent.getActivity(this, 0, intent, pendingIntentFlags());
    }

    private static int pendingIntentFlags() {
        return Build.VERSION.SDK_INT >= Build.VERSION_CODES.M
            ? PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE
            : PendingIntent.FLAG_UPDATE_CURRENT;
    }
}
