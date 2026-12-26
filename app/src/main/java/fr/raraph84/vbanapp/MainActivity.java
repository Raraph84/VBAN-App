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
    private static final int HEADER_SIZE = 28;
    private static final int OFFSET_FORMAT_SR = 4;
    private static final int OFFSET_FORMAT_NBS = 5;
    private static final int OFFSET_FORMAT_NBC = 6;
    private static final int OFFSET_FORMAT_BIT = 7;
    private static final int SR_44100 = 16;
    private static final int CHANNELS_STEREO = 1;
    private static final int PCM_16BIT = 1;
    private static final int BYTES_PER_SAMPLE = 2;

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
            AudioTrack track = new AudioTrack.Builder().setAudioAttributes(new AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_MEDIA).setContentType(AudioAttributes.CONTENT_TYPE_MUSIC).build()).setAudioFormat(new AudioFormat.Builder().setEncoding(AudioFormat.ENCODING_PCM_16BIT).setSampleRate(44100).setChannelMask(AudioFormat.CHANNEL_OUT_STEREO).build()).setBufferSizeInBytes(4096).setTransferMode(AudioTrack.MODE_STREAM).build();
            track.play();

            try (DatagramSocket socket = new DatagramSocket(PORT)) {
                byte[] buffer = new byte[1500];
                while (true) {
                    DatagramPacket packet = new DatagramPacket(buffer, buffer.length);
                    socket.receive(packet);

                    byte[] data = packet.getData();
                    int len = packet.getLength();
                    if (len < HEADER_SIZE || data[0] != 'V' || data[1] != 'B' || data[2] != 'A' || data[3] != 'N')
                        continue;
                    if (data[OFFSET_FORMAT_SR] != SR_44100 || data[OFFSET_FORMAT_NBC] != CHANNELS_STEREO || data[OFFSET_FORMAT_BIT] != PCM_16BIT)
                        continue;

                    int samples = ((data[OFFSET_FORMAT_NBS] & 0xFF) + 1) * 2;
                    if (len < HEADER_SIZE + samples * BYTES_PER_SAMPLE) continue;
                    short[] pcm = new short[samples];
                    for (int i = 0; i < samples; i++) {
                        pcm[i] = (short) ((data[HEADER_SIZE + i * BYTES_PER_SAMPLE] & 0xFF) | (data[HEADER_SIZE + i * BYTES_PER_SAMPLE + 1] << 8));
                    }

                    track.write(pcm, 0, samples);
                }
            } catch (Exception e) {
                Log.e("VBAN", "error", e);
            }
        }).start();
    }
}