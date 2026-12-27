package fr.raraph84.vbanapp;

import android.app.Service;
import android.content.Intent;
import android.media.AudioAttributes;
import android.media.AudioFormat;
import android.media.AudioTrack;
import android.os.IBinder;
import android.util.Log;

import java.net.DatagramPacket;
import java.net.DatagramSocket;

public class VbanReceiveService extends Service {
    private DatagramSocket socket;
    private AudioTrack track;
    private VbanNotification notification;
    private volatile boolean paused;
    private volatile boolean destroyed;

    @Override
    public void onCreate() {
        super.onCreate();
        MainActivity.updateReceiver(true, null, null);

        notification = new VbanNotification(this, () -> setPaused(false), () -> setPaused(true));
        startForeground(1, notification.build());

        new Thread(() -> {
            int trackEncoding = 0;
            int trackSampleRate = 0;
            int trackChannelMask = 0;

            try {
                socket = new DatagramSocket(
                        getSharedPreferences("vban", MODE_PRIVATE).getInt("receivePort", MainActivity.DEFAULT_PORT));
            } catch (Exception e) {
                MainActivity.toast(R.string.receive_port_unavailable);
                stopSelf();
                return;
            }

            try {
                byte[] buffer = new byte[1500];
                while (!socket.isClosed()) {
                    DatagramPacket packet = new DatagramPacket(buffer, buffer.length);
                    socket.receive(packet);

                    VbanPacket vban = VbanPacket.deserialize(packet.getData(), packet.getLength());
                    if (vban == null) continue;
                    if (vban.protocol != VbanPacket.Protocol.AUDIO || vban.codec != VbanPacket.Codec.PCM) continue;

                    if (destroyed) break;
                    MainActivity.updateReceiver(true, vban,
                            packet.getAddress().getHostAddress() + ":" + packet.getPort());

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
                        int minBufferSize = AudioTrack.getMinBufferSize(sampleRate, channelMask, encoding);
                        track = new AudioTrack.Builder().setAudioAttributes(
                                        new AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_MEDIA)
                                                .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC).build()).setAudioFormat(
                                        new AudioFormat.Builder().setEncoding(encoding).setSampleRate(sampleRate)
                                                .setChannelMask(channelMask).build()).setBufferSizeInBytes(minBufferSize)
                                .setTransferMode(AudioTrack.MODE_STREAM).build();
                        if (paused) track.pause();
                        else track.play();
                        trackEncoding = encoding;
                        trackSampleRate = sampleRate;
                        trackChannelMask = channelMask;
                    }

                    if (!paused) track.write(vban.audioData, 0, vban.audioData.length);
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
    public int onStartCommand(Intent intent, int flags, int startId) {
        if (intent != null && VbanNotification.ACTION_TOGGLE_PAUSE.equals(intent.getAction())) setPaused(!paused);
        return START_STICKY;
    }

    private void setPaused(boolean value) {
        paused = value;
        if (track != null) {
            if (paused) track.pause();
            else track.play();
        }
        notification.setPaused(paused);
    }

    @Override
    public void onDestroy() {
        super.onDestroy();
        destroyed = true;
        MainActivity.updateReceiver(false, null, null);
        if (socket != null) socket.close();
        notification.release();
    }

    @Override
    public IBinder onBind(Intent intent) {
        return null;
    }
}
