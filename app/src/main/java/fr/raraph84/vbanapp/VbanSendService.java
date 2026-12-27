package fr.raraph84.vbanapp;

import android.app.*;
import android.content.Intent;
import android.os.Build;
import android.os.IBinder;

public class VbanSendService extends Service {
    @Override
    public void onCreate() {
        super.onCreate();
        MainActivity.updateSender(true);

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O)
            getSystemService(NotificationManager.class).createNotificationChannel(
                    new NotificationChannel("vban_send", "VBAN send", NotificationManager.IMPORTANCE_LOW));

        Notification.Builder builder = Build.VERSION.SDK_INT >= Build.VERSION_CODES.O ? new Notification.Builder(this,
                "vban_send") : new Notification.Builder(this);
        startForeground(2, builder.setContentTitle("VBAN").setContentText("Sending audio")
                .setSmallIcon(android.R.drawable.ic_media_play).setContentIntent(
                        PendingIntent.getActivity(this, 0, new Intent(this, MainActivity.class),
                                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE)).setOngoing(true)
                .build());
    }

    @Override
    public int onStartCommand(Intent intent, int flags, int startId) {
        return START_STICKY;
    }

    @Override
    public void onDestroy() {
        super.onDestroy();
        MainActivity.updateSender(false);
    }

    @Override
    public IBinder onBind(Intent intent) {
        return null;
    }
}
