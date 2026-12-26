package fr.raraph84.vbanapp;

import android.media.AudioAttributes;
import android.media.AudioFormat;
import android.media.AudioTrack;
import android.os.Bundle;
import android.util.Log;
import androidx.activity.EdgeToEdge;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.graphics.Insets;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowInsetsCompat;

import java.net.DatagramPacket;
import java.net.DatagramSocket;

public class MainActivity extends AppCompatActivity {

    private static final int PORT = 6980;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        EdgeToEdge.enable(this);
        setContentView(R.layout.activity_main);
        ViewCompat.setOnApplyWindowInsetsListener(findViewById(R.id.main), (v, insets) -> {
            Insets systemBars = insets.getInsets(WindowInsetsCompat.Type.systemBars());
            v.setPadding(systemBars.left, systemBars.top, systemBars.right, systemBars.bottom);
            return insets;
        });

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
}