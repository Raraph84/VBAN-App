package fr.raraph84.vbanapp;

import android.Manifest;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.os.Build;
import android.os.Bundle;
import android.widget.Button;
import android.widget.EditText;
import android.widget.TextView;
import android.widget.Toast;
import androidx.activity.EdgeToEdge;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.app.ActivityCompat;
import androidx.core.content.ContextCompat;
import androidx.core.graphics.Insets;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowInsetsCompat;

public class MainActivity extends AppCompatActivity {
    private static MainActivity instance;
    private static boolean lastRunning;
    private static VbanPacket lastPacket;
    private static String lastSource;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        instance = this;
        EdgeToEdge.enable(this);
        setContentView(R.layout.activity_main);
        ViewCompat.setOnApplyWindowInsetsListener(findViewById(R.id.main), (v, insets) -> {
            Insets systemBars = insets.getInsets(WindowInsetsCompat.Type.systemBars());
            v.setPadding(systemBars.left, systemBars.top, systemBars.right, systemBars.bottom);
            return insets;
        });

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU && ContextCompat.checkSelfPermission(this,
                Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED)
            ActivityCompat.requestPermissions(this, new String[]{Manifest.permission.POST_NOTIFICATIONS}, 0);

        ((EditText) findViewById(R.id.port)).setText(String.valueOf(
                getSharedPreferences("vban", MODE_PRIVATE).getInt("receivePort", VbanService.DEFAULT_PORT)));

        Button toggle = findViewById(R.id.toggle);
        render();
        toggle.setOnClickListener(v -> {
            if (lastRunning) stopService(new Intent(this, VbanService.class));
            else {
                String text = ((EditText) findViewById(R.id.port)).getText().toString();
                int port = text.isEmpty() ? 0 : Integer.parseInt(text);
                if (port < 1 || port > 65535) {
                    Toast.makeText(this, R.string.invalid_port, Toast.LENGTH_SHORT).show();
                    return;
                }
                getSharedPreferences("vban", MODE_PRIVATE).edit().putInt("receivePort", port).apply();
                ContextCompat.startForegroundService(this, new Intent(this, VbanService.class));
            }
        });
    }

    public static void toast(int res) {
        if (instance == null) return;
        instance.runOnUiThread(() -> Toast.makeText(instance, res, Toast.LENGTH_SHORT).show());
    }

    public static void updateReceiver(boolean running, VbanPacket packet, String source) {
        boolean samePacket = packet == null ? lastPacket == null : lastPacket != null && source.equals(
                lastSource) && lastPacket.sampleRate == packet.sampleRate && lastPacket.channels == packet.channels && lastPacket.bitResolution == packet.bitResolution && lastPacket.streamName.equals(
                packet.streamName);
        if (running == lastRunning && samePacket) return;
        lastRunning = running;
        lastPacket = packet;
        lastSource = source;
        render();
    }

    private static void render() {
        if (instance == null) return;
        instance.runOnUiThread(() -> {
            ((EditText) instance.findViewById(R.id.port)).setEnabled(!lastRunning);
            ((Button) instance.findViewById(R.id.toggle)).setText(
                    lastRunning ? R.string.stop_listening : R.string.start_listening);
            ((TextView) instance.findViewById(R.id.info_source)).setText(lastPacket == null ? "-" : lastSource);
            ((TextView) instance.findViewById(R.id.info_stream)).setText(
                    lastPacket == null ? "-" : lastPacket.streamName);
            ((TextView) instance.findViewById(R.id.info_encoding)).setText(
                    lastPacket == null ? "-" : lastPacket.bitResolution.name());
            ((TextView) instance.findViewById(R.id.info_sample_rate)).setText(
                    lastPacket == null ? "-" : lastPacket.sampleRate.hz + " Hz");
            ((TextView) instance.findViewById(R.id.info_channels)).setText(
                    lastPacket == null ? "-" : String.valueOf(lastPacket.channels));
        });
    }

    @Override
    protected void onDestroy() {
        super.onDestroy();
        instance = null;
    }
}