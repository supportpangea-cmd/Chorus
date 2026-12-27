package com.chorus.app;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.app.Service;
import android.content.Intent;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.media.MediaMetadata;
import android.media.session.MediaSession;
import android.media.session.PlaybackState;
import android.os.IBinder;

import java.io.InputStream;
import java.net.URL;

public class PlayerService extends Service {

    private static final String CHANNEL = "player";
    private MediaSession session;
    private String title = "", artist = "", cover = "";
    private boolean playing;
    private long duration, position;
    private Bitmap art;

    @Override
    public void onCreate() {
        super.onCreate();
        getSystemService(NotificationManager.class).createNotificationChannel(
                new NotificationChannel(CHANNEL, "Плеер", NotificationManager.IMPORTANCE_LOW));
        session = new MediaSession(this, "Chorus");
        session.setCallback(new MediaSession.Callback() {
            @Override public void onPlay() { MainActivity.command("play", 0); }
            @Override public void onPause() { MainActivity.command("pause", 0); }
            @Override public void onSkipToNext() { MainActivity.command("next", 0); }
            @Override public void onSkipToPrevious() { MainActivity.command("prev", 0); }
            @Override public void onSeekTo(long ms) { MainActivity.command("seek", ms); }
        });
        session.setActive(true);
    }

    @Override
    public int onStartCommand(Intent intent, int flags, int startId) {
        if (intent == null) return START_NOT_STICKY;
        String action = intent.getAction();
        if (action != null) {
            MainActivity.command(action, 0);
            return START_NOT_STICKY;
        }
        title = intent.getStringExtra("title");
        artist = intent.getStringExtra("artist");
        playing = intent.getBooleanExtra("playing", false);
        duration = intent.getLongExtra("duration", 0);
        position = intent.getLongExtra("position", 0);
        String url = intent.getStringExtra("cover");
        if (!url.equals(cover)) {
            cover = url;
            art = null;
            if (!url.isEmpty()) loadCover(url);
        }
        publish();
        return START_NOT_STICKY;
    }

    private void loadCover(String url) {
        new Thread(() -> {
            try (InputStream in = new URL(url).openStream()) {
                Bitmap full = BitmapFactory.decodeStream(in);
                if (full == null) return;
                Bitmap small = Bitmap.createScaledBitmap(full, 512, 512, true);
                getMainExecutorCompat(() -> {
                    if (url.equals(cover)) {
                        art = small;
                        publish();
                    }
                });
            } catch (Exception ignored) {
            }
        }).start();
    }

    private void getMainExecutorCompat(Runnable task) {
        new android.os.Handler(getMainLooper()).post(task);
    }

    private void publish() {
        session.setMetadata(new MediaMetadata.Builder()
                .putString(MediaMetadata.METADATA_KEY_TITLE, title)
                .putString(MediaMetadata.METADATA_KEY_ARTIST, artist)
                .putLong(MediaMetadata.METADATA_KEY_DURATION, duration)
                .putBitmap(MediaMetadata.METADATA_KEY_ALBUM_ART, art)
                .build());
        session.setPlaybackState(new PlaybackState.Builder()
                .setActions(PlaybackState.ACTION_PLAY | PlaybackState.ACTION_PAUSE
                        | PlaybackState.ACTION_PLAY_PAUSE | PlaybackState.ACTION_SEEK_TO
                        | PlaybackState.ACTION_SKIP_TO_NEXT | PlaybackState.ACTION_SKIP_TO_PREVIOUS)
                .setState(playing ? PlaybackState.STATE_PLAYING : PlaybackState.STATE_PAUSED,
                        position, playing ? 1f : 0f)
                .build());

        PendingIntent open = PendingIntent.getActivity(this, 0,
                new Intent(this, MainActivity.class), PendingIntent.FLAG_IMMUTABLE);

        Notification notification = new Notification.Builder(this, CHANNEL)
                .setSmallIcon(android.R.drawable.ic_media_play)
                .setContentTitle(title)
                .setContentText(artist)
                .setLargeIcon(art)
                .setContentIntent(open)
                .setOngoing(playing)
                .setVisibility(Notification.VISIBILITY_PUBLIC)
                .addAction(button(android.R.drawable.ic_media_previous, "Назад", "prev"))
                .addAction(button(playing ? android.R.drawable.ic_media_pause
                        : android.R.drawable.ic_media_play, "Пауза", playing ? "pause" : "play"))
                .addAction(button(android.R.drawable.ic_media_next, "Вперед", "next"))
                .setStyle(new Notification.MediaStyle()
                        .setMediaSession(session.getSessionToken())
                        .setShowActionsInCompactView(0, 1, 2))
                .build();
        startForeground(1, notification);
    }

    private Notification.Action button(int icon, String label, String action) {
        PendingIntent intent = PendingIntent.getService(this, action.hashCode(),
                new Intent(this, PlayerService.class).setAction(action),
                PendingIntent.FLAG_IMMUTABLE);
        return new Notification.Action.Builder(
                android.graphics.drawable.Icon.createWithResource(this, icon), label, intent).build();
    }

    @Override
    public void onTaskRemoved(Intent root) {
        stopSelf();
    }

    @Override
    public void onDestroy() {
        session.release();
        super.onDestroy();
    }

    @Override
    public IBinder onBind(Intent intent) {
        return null;
    }
}
