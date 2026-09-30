package com.example.musicapp;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.app.Service;
import android.content.Context;
import android.content.Intent;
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

import androidx.core.app.NotificationCompat;

import java.io.File;
import java.util.ArrayList;
import java.util.List;

// Plays one album, track 1 to the last, from the album grid's Play button. A foreground
// service (not PlayerActivity's own MediaPlayer) so playback keeps going with the screen
// off or the app in the background, with Pause/Play and Stop in its notification.
// MainActivity2 binds to it for the current state, to show Play or Pause on each tile.
public class AlbumPlaybackService extends Service {

    public enum State { IDLE, PLAYING, PAUSED }

    public interface StateListener {
        void onStateChanged(State state, String albumKey);
    }

    public class LocalBinder extends Binder {
        public AlbumPlaybackService getService() {
            return AlbumPlaybackService.this;
        }
    }

    static final String ACTION_TOGGLE = "com.example.musicapp.album.TOGGLE";
    static final String ACTION_STOP = "com.example.musicapp.album.STOP";

    private static final String CHANNEL_ID = "album_playback";
    private static final int NOTIFICATION_ID = 1;
    private static final int FOCUS_LOSS_DEBOUNCE_MS = 400; // same as PlayerActivity - short system chimes shouldn't pause playback

    // Same-process handle so PlayerActivity can pause album playback without binding.
    private static AlbumPlaybackService instance;

    private final IBinder binder = new LocalBinder();
    private final List<StateListener> listeners = new ArrayList<>();
    private final Handler handler = new Handler(Looper.getMainLooper());

    private MediaPlayer mediaPlayer;
    private AlbumQueue queue;
    private String albumName;
    private State state = State.IDLE;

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
        handler.removeCallbacksAndMessages(null);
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

    // Starts the album from track 1. The caller also startService()s this service first,
    // so it outlives MainActivity2's binding.
    public void playAlbum(String albumKey, String name, List<File> tracks, List<String> titles) {
        releasePlayer();
        queue = new AlbumQueue(albumKey, tracks, titles);
        albumName = name;
        requestAudioFocus();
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
        setState(State.PAUSED);
        // Paused: the notification stays (with Play) but becomes swipe-dismissable.
        stopForeground(false);
        notifyManager();
    }

    public void resume() {
        if (state != State.PAUSED || mediaPlayer == null) return;
        requestAudioFocus();
        mediaPlayer.start();
        setState(State.PLAYING);
        startForeground(NOTIFICATION_ID, buildNotification());
    }

    public void stop() {
        releasePlayer();
        abandonAudioFocus();
        queue = null;
        albumName = null;
        setState(State.IDLE);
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
                setState(State.PLAYING);
                startForeground(NOTIFICATION_ID, buildNotification());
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
        String key = getAlbumKey();
        for (StateListener listener : new ArrayList<>(listeners)) {
            listener.onStateChanged(state, key);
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

    private void notifyManager() {
        NotificationManager manager = (NotificationManager) getSystemService(Context.NOTIFICATION_SERVICE);
        manager.notify(NOTIFICATION_ID, buildNotification());
    }

    private Notification buildNotification() {
        boolean playing = state == State.PLAYING;
        return new NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_album_play)
            .setContentTitle(albumName)
            .setContentText(queue != null ? queue.currentTitle() : null)
            .setContentIntent(activityIntent())
            .setDeleteIntent(serviceIntent(ACTION_STOP, 2))
            .setOngoing(playing)
            .setOnlyAlertOnce(true)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .addAction(playing ? R.drawable.ic_album_pause : R.drawable.ic_album_play,
                playing ? "Pause" : "Play", serviceIntent(ACTION_TOGGLE, 1))
            .addAction(0, "Stop", serviceIntent(ACTION_STOP, 3))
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
