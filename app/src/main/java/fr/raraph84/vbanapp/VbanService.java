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

    private DatagramSocket socket;
    private AudioTrack track;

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
            int trackEncoding = 0;
            int trackSampleRate = 0;
            int trackChannelMask = 0;

            try {
                socket = new DatagramSocket(PORT);
                byte[] buffer = new byte[1500];
                while (!socket.isClosed()) {
                    DatagramPacket packet = new DatagramPacket(buffer, buffer.length);
                    socket.receive(packet);

                    VbanPacket vban = VbanPacket.deserialize(packet.getData(), packet.getLength());
                    if (vban == null) continue;
                    if (vban.protocol != VbanPacket.Protocol.AUDIO || vban.codec != VbanPacket.Codec.PCM) continue;

                    int encoding = vban.bitResolution.androidEncoding;
                    VbanPacket.ChannelLayout layout = VbanPacket.ChannelLayout.fromChannels(vban.channels);
                    if (encoding == -1 || layout == null) continue;
                    int channelMask = layout.androidChannelMask;
                    int sampleRate = vban.sampleRate.hz;

                    if (track == null || encoding != trackEncoding || sampleRate != trackSampleRate || channelMask != trackChannelMask) {
                        if (track != null) {
                            track.stop();
                            track.release();
                        }
                        track = new AudioTrack.Builder().setAudioAttributes(
                                        new AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_MEDIA)
                                                .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC).build()).setAudioFormat(
                                        new AudioFormat.Builder().setEncoding(encoding).setSampleRate(sampleRate)
                                                .setChannelMask(channelMask).build()).setBufferSizeInBytes(4096)
                                .setTransferMode(AudioTrack.MODE_STREAM).build();
                        track.play();
                        trackEncoding = encoding;
                        trackSampleRate = sampleRate;
                        trackChannelMask = channelMask;
                    }

                    track.write(vban.audioData, 0, vban.audioData.length);
                }
            } catch (Exception e) {
                if (socket == null || !socket.isClosed()) Log.e("VBAN", "error", e);
            } finally {
                if (track != null) {
                    track.stop();
                    track.release();
                }
            }
        }).start();
    }

    @Override
    public void onDestroy() {
        super.onDestroy();
        if (socket != null) socket.close();
    }

    @Override
    public IBinder onBind(Intent intent) {
        return null;
    }
}
