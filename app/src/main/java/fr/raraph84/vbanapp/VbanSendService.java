package fr.raraph84.vbanapp;

import android.Manifest;
import android.app.*;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.media.AudioFormat;
import android.media.AudioRecord;
import android.media.MediaRecorder;
import android.os.Build;
import android.os.IBinder;
import android.util.Log;

import java.net.DatagramPacket;
import java.net.DatagramSocket;
import java.net.InetAddress;

public class VbanSendService extends Service {
    private AudioRecord record;
    private DatagramSocket socket;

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

        if (checkSelfPermission(Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) {
            stopSelf();
            return;
        }

        int sampleRate = getSharedPreferences("vban", MODE_PRIVATE).getInt("sendSampleRate", 48000);
        VbanPacket.BitResolution resolution = VbanPacket.BitResolution.valueOf(
                getSharedPreferences("vban", MODE_PRIVATE).getString("sendResolution", "INT_16"));
        String stream = getSharedPreferences("vban", MODE_PRIVATE).getString("sendStream", "Stream1");
        String ip = getSharedPreferences("vban", MODE_PRIVATE).getString("sendIp", "");
        int port = getSharedPreferences("vban", MODE_PRIVATE).getInt("sendPort", MainActivity.DEFAULT_PORT);

        int bufferSize = AudioRecord.getMinBufferSize(sampleRate, AudioFormat.CHANNEL_IN_STEREO,
                resolution.androidEncoding);
        record = new AudioRecord(MediaRecorder.AudioSource.MIC, sampleRate, AudioFormat.CHANNEL_IN_STEREO,
                resolution.androidEncoding, bufferSize);
        record.startRecording();

        new Thread(() -> {
            try {
                InetAddress address = InetAddress.getByName(ip);
                socket = new DatagramSocket();
                byte[] buffer = new byte[bufferSize];
                long frameNumber = 0;
                while (record.getRecordingState() == AudioRecord.RECORDSTATE_RECORDING) {
                    int read = record.read(buffer, 0, buffer.length);
                    if (read <= 0) continue;
                    for (int offset = 0; offset < read; offset += 1024) {
                        int length = Math.min(1024, read - offset);
                        byte[] audioData = new byte[length];
                        System.arraycopy(buffer, offset, audioData, 0, length);
                        VbanPacket packet = new VbanPacket(VbanPacket.SampleRate.fromHz(sampleRate),
                                length / (2 * resolution.bytesPerSample), 2, resolution, VbanPacket.Protocol.AUDIO,
                                VbanPacket.Codec.PCM, stream, frameNumber++, audioData);
                        byte[] serialized = packet.serialize();
                        socket.send(new DatagramPacket(serialized, serialized.length, address, port));
                    }
                }
            } catch (Exception e) {
                Log.e("VBAN", "error", e);
            }
        }).start();
    }

    @Override
    public int onStartCommand(Intent intent, int flags, int startId) {
        return START_STICKY;
    }

    @Override
    public void onDestroy() {
        super.onDestroy();
        MainActivity.updateSender(false);
        if (record != null) {
            record.stop();
            record.release();
        }
        if (socket != null) socket.close();
    }

    @Override
    public IBinder onBind(Intent intent) {
        return null;
    }
}
