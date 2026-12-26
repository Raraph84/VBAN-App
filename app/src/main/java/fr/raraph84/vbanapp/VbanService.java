package fr.raraph84.vbanapp;

import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.Service;
import android.content.Intent;
import android.media.AudioAttributes;
import android.media.AudioFormat;
import android.media.AudioTrack;
import android.os.Build;
import android.os.IBinder;
import android.util.Log;
import androidx.core.app.NotificationCompat;

import java.net.DatagramPacket;
import java.net.DatagramSocket;

public class VbanService extends Service {

    private static final int PORT = 6980;
    private static final String CHANNEL_ID = "vban";

    @Override
    public void onCreate() {
        super.onCreate();

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            NotificationManager nm = getSystemService(NotificationManager.class);
            nm.createNotificationChannel(
                    new NotificationChannel(CHANNEL_ID, "VBAN", NotificationManager.IMPORTANCE_LOW));
        }

        startForeground(1, new NotificationCompat.Builder(this, CHANNEL_ID).setContentTitle("VBAN")
                .setContentText("Receiving audio").setSmallIcon(android.R.drawable.ic_media_play).build());

        new Thread(() -> {
            AudioTrack track = new AudioTrack.Builder().setAudioAttributes(
                            new AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_MEDIA)
                                    .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC).build()).setAudioFormat(
                            new AudioFormat.Builder().setEncoding(AudioFormat.ENCODING_PCM_16BIT).setSampleRate(44100)
                                    .setChannelMask(AudioFormat.CHANNEL_OUT_STEREO).build()).setBufferSizeInBytes(4096)
                    .setTransferMode(AudioTrack.MODE_STREAM).build();
            track.play();

            try (DatagramSocket socket = new DatagramSocket(PORT)) {
                byte[] buffer = new byte[1500];
                while (true) {
                    DatagramPacket packet = new DatagramPacket(buffer, buffer.length);
                    socket.receive(packet);

                    VbanPacket vban = VbanPacket.deserialize(packet.getData(), packet.getLength());
                    if (vban == null) continue;
                    if (vban.protocol != VbanPacket.Protocol.AUDIO || vban.codec != VbanPacket.Codec.PCM) continue;
                    if (vban.sampleRate != VbanPacket.SampleRate.SR_44100 || vban.channels != 2 || vban.bitResolution != VbanPacket.BitResolution.INT_16)
                        continue;

                    short[] pcm = new short[vban.audioData.length / 2];
                    for (int i = 0; i < pcm.length; i++) {
                        pcm[i] = (short) ((vban.audioData[i * 2] & 0xFF) | (vban.audioData[i * 2 + 1] << 8));
                    }

                    track.write(pcm, 0, pcm.length);
                }
            } catch (Exception e) {
                Log.e("VBAN", "error", e);
            }
        }).start();
    }

    @Override
    public IBinder onBind(Intent intent) {
        return null;
    }
}
