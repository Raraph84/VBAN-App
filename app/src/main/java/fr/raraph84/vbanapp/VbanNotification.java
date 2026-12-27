package fr.raraph84.vbanapp;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.app.Service;
import android.content.Intent;
import android.graphics.drawable.Icon;
import android.media.session.MediaSession;
import android.media.session.PlaybackState;
import android.os.Build;

public class VbanNotification {
    public static final String ACTION_TOGGLE_PAUSE = "fr.raraph84.vbanapp.TOGGLE_PAUSE";
    private static final String CHANNEL_ID = "vban";
    private static final int NOTIFICATION_ID = 1;

    private final Service service;
    private final MediaSession mediaSession;
    private boolean paused;

    public VbanNotification(Service service, Runnable onPlay, Runnable onPause) {
        this.service = service;

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            NotificationManager nm = service.getSystemService(NotificationManager.class);
            nm.createNotificationChannel(
                    new NotificationChannel(CHANNEL_ID, "VBAN", NotificationManager.IMPORTANCE_LOW));
        }

        mediaSession = new MediaSession(service, "VBAN");
        mediaSession.setCallback(new MediaSession.Callback() {
            @Override
            public void onPlay() {
                onPlay.run();
            }

            @Override
            public void onPause() {
                onPause.run();
            }
        });
        mediaSession.setActive(true);
        mediaSession.setPlaybackState(playbackState());
    }

    public Notification build() {
        PendingIntent contentIntent = PendingIntent.getActivity(service, 0, new Intent(service, MainActivity.class),
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);

        PendingIntent toggleIntent = PendingIntent.getService(service, 1,
                new Intent(service, VbanService.class).setAction(ACTION_TOGGLE_PAUSE),
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);

        Notification.Action action = new Notification.Action.Builder(Icon.createWithResource(service,
                paused ? android.R.drawable.ic_media_play : android.R.drawable.ic_media_pause),
                paused ? "Play" : "Pause", toggleIntent).build();

        Notification.Builder builder = Build.VERSION.SDK_INT >= Build.VERSION_CODES.O ? new Notification.Builder(
                service, CHANNEL_ID) : new Notification.Builder(service);

        return builder.setContentTitle("VBAN").setContentText(paused ? "Paused" : "Receiving audio")
                .setSmallIcon(android.R.drawable.ic_media_play).setContentIntent(contentIntent).setOngoing(true)
                .setVisibility(Notification.VISIBILITY_PUBLIC).addAction(action).setStyle(
                        new Notification.MediaStyle().setMediaSession(mediaSession.getSessionToken())
                                .setShowActionsInCompactView(0)).build();
    }

    public void setPaused(boolean paused) {
        this.paused = paused;
        mediaSession.setPlaybackState(playbackState());
        service.getSystemService(NotificationManager.class).notify(NOTIFICATION_ID, build());
    }

    public void release() {
        mediaSession.setActive(false);
        mediaSession.release();
    }

    private PlaybackState playbackState() {
        return new PlaybackState.Builder().setActions(
                        PlaybackState.ACTION_PLAY | PlaybackState.ACTION_PAUSE | PlaybackState.ACTION_PLAY_PAUSE)
                .setState(paused ? PlaybackState.STATE_PAUSED : PlaybackState.STATE_PLAYING,
                        PlaybackState.PLAYBACK_POSITION_UNKNOWN, 1.0f).build();
    }
}
