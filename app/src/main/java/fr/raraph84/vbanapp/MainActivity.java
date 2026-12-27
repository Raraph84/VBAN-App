package fr.raraph84.vbanapp;

import android.Manifest;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.os.Build;
import android.os.Bundle;
import android.widget.*;
import androidx.activity.EdgeToEdge;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.app.ActivityCompat;
import androidx.core.content.ContextCompat;
import androidx.core.graphics.Insets;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowInsetsCompat;

import java.util.Arrays;
import java.util.Comparator;
import java.util.List;
import java.util.stream.Collectors;

public class MainActivity extends AppCompatActivity {
    public static final int DEFAULT_PORT = 6980;

    private static MainActivity instance;
    private static boolean lastReceivingRunning;
    private static VbanPacket lastPacket;
    private static String lastSource;
    private static boolean lastSendingRunning;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        instance = this;
        EdgeToEdge.enable(this);
        setContentView(R.layout.activity_main);
        ViewCompat.setOnApplyWindowInsetsListener(findViewById(R.id.main), (v, insets) -> {
            Insets bars = insets.getInsets(WindowInsetsCompat.Type.systemBars() | WindowInsetsCompat.Type.ime());
            v.setPadding(bars.left, bars.top, bars.right, bars.bottom);
            return insets;
        });

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU && ContextCompat.checkSelfPermission(this,
                Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED)
            ActivityCompat.requestPermissions(this, new String[]{Manifest.permission.POST_NOTIFICATIONS}, 0);

        if (Build.VERSION.SDK_INT >= 37 && ContextCompat.checkSelfPermission(this,
                Manifest.permission.ACCESS_LOCAL_NETWORK) != PackageManager.PERMISSION_GRANTED)
            ActivityCompat.requestPermissions(this, new String[]{Manifest.permission.ACCESS_LOCAL_NETWORK}, 2);

        ((EditText) findViewById(R.id.receive_port)).setText(
                String.valueOf(getSharedPreferences("vban", MODE_PRIVATE).getInt("receivePort", DEFAULT_PORT)));
        ((EditText) findViewById(R.id.send_ip)).setText(
                getSharedPreferences("vban", MODE_PRIVATE).getString("sendIp", ""));
        ((EditText) findViewById(R.id.send_port)).setText(
                String.valueOf(getSharedPreferences("vban", MODE_PRIVATE).getInt("sendPort", DEFAULT_PORT)));
        ((EditText) findViewById(R.id.send_stream)).setText(
                getSharedPreferences("vban", MODE_PRIVATE).getString("sendStream", "Stream1"));

        List<String> sampleRateNames = Arrays.stream(VbanPacket.SampleRate.values())
                .sorted(Comparator.comparingInt(a -> a.hz)).map(sr -> String.valueOf(sr.hz))
                .collect(Collectors.toList());
        Spinner sampleRate = findViewById(R.id.send_sample_rate);
        ArrayAdapter<String> sampleRateAdapter = new ArrayAdapter<>(this, android.R.layout.simple_spinner_item,
                sampleRateNames);
        sampleRateAdapter.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item);
        sampleRate.setAdapter(sampleRateAdapter);
        sampleRate.setSelection(sampleRateNames.indexOf(
                String.valueOf(getSharedPreferences("vban", MODE_PRIVATE).getInt("sendSampleRate", 48000))));

        List<String> resolutionNames = Arrays.stream(VbanPacket.BitResolution.values())
                .filter(r -> r.androidEncoding != -1).map(Enum::name).collect(Collectors.toList());
        Spinner resolution = findViewById(R.id.send_resolution);
        ArrayAdapter<String> resolutionAdapter = new ArrayAdapter<>(this, android.R.layout.simple_spinner_item,
                resolutionNames);
        resolutionAdapter.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item);
        resolution.setAdapter(resolutionAdapter);
        resolution.setSelection(resolutionNames.indexOf(
                getSharedPreferences("vban", MODE_PRIVATE).getString("sendResolution", "INT_16")));

        render();
        findViewById(R.id.receive_toggle).setOnClickListener(v -> {
            if (lastReceivingRunning) stopService(new Intent(this, VbanReceiveService.class));
            else {
                String text = ((EditText) findViewById(R.id.receive_port)).getText().toString();
                int port = text.isEmpty() ? 0 : Integer.parseInt(text);
                if (port < 1 || port > 65535) {
                    Toast.makeText(this, R.string.invalid_port, Toast.LENGTH_SHORT).show();
                    return;
                }
                getSharedPreferences("vban", MODE_PRIVATE).edit().putInt("receivePort", port).apply();
                ContextCompat.startForegroundService(this, new Intent(this, VbanReceiveService.class));
            }
        });

        findViewById(R.id.send_toggle).setOnClickListener(v -> {
            if (lastSendingRunning) stopService(new Intent(this, VbanSendService.class));
            else {
                if (ContextCompat.checkSelfPermission(this,
                        Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) {
                    ActivityCompat.requestPermissions(this, new String[]{Manifest.permission.RECORD_AUDIO}, 1);
                    return;
                }
                String ip = ((EditText) findViewById(R.id.send_ip)).getText().toString();
                String text = ((EditText) findViewById(R.id.send_port)).getText().toString();
                int port = text.isEmpty() ? 0 : Integer.parseInt(text);
                if (!ip.matches("\\d{1,3}(\\.\\d{1,3}){3}")) {
                    Toast.makeText(this, R.string.invalid_ip, Toast.LENGTH_SHORT).show();
                    return;
                }
                if (port < 1 || port > 65535) {
                    Toast.makeText(this, R.string.invalid_port, Toast.LENGTH_SHORT).show();
                    return;
                }
                String stream = ((EditText) findViewById(R.id.send_stream)).getText().toString();
                int sendSampleRate = Integer.parseInt(
                        ((Spinner) findViewById(R.id.send_sample_rate)).getSelectedItem().toString());
                String sendResolution = ((Spinner) findViewById(R.id.send_resolution)).getSelectedItem().toString();
                getSharedPreferences("vban", MODE_PRIVATE).edit().putString("sendIp", ip).putInt("sendPort", port)
                        .putString("sendStream", stream).putInt("sendSampleRate", sendSampleRate)
                        .putString("sendResolution", sendResolution).apply();
                ContextCompat.startForegroundService(this, new Intent(this, VbanSendService.class));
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
        if (running == lastReceivingRunning && samePacket) return;
        lastReceivingRunning = running;
        lastPacket = packet;
        lastSource = source;
        render();
    }

    public static void updateSender(boolean running) {
        if (running == lastSendingRunning) return;
        lastSendingRunning = running;
        render();
    }

    private static void render() {
        if (instance == null) return;
        instance.runOnUiThread(() -> {
            instance.findViewById(R.id.receive_port).setEnabled(!lastReceivingRunning);
            ((Button) instance.findViewById(R.id.receive_toggle)).setText(
                    lastReceivingRunning ? R.string.stop_receiving : R.string.start_receiving);
            ((TextView) instance.findViewById(R.id.receive_info_source)).setText(lastPacket == null ? "-" : lastSource);
            ((TextView) instance.findViewById(R.id.receive_info_stream)).setText(
                    lastPacket == null ? "-" : lastPacket.streamName);
            ((TextView) instance.findViewById(R.id.receive_info_encoding)).setText(
                    lastPacket == null ? "-" : lastPacket.bitResolution.name());
            ((TextView) instance.findViewById(R.id.receive_info_sample_rate)).setText(
                    lastPacket == null ? "-" : lastPacket.sampleRate.hz + " Hz");
            ((TextView) instance.findViewById(R.id.receive_info_channels)).setText(
                    lastPacket == null ? "-" : String.valueOf(lastPacket.channels));
            instance.findViewById(R.id.send_ip).setEnabled(!lastSendingRunning);
            instance.findViewById(R.id.send_port).setEnabled(!lastSendingRunning);
            instance.findViewById(R.id.send_stream).setEnabled(!lastSendingRunning);
            instance.findViewById(R.id.send_sample_rate).setEnabled(!lastSendingRunning);
            instance.findViewById(R.id.send_resolution).setEnabled(!lastSendingRunning);
            ((Button) instance.findViewById(R.id.send_toggle)).setText(
                    lastSendingRunning ? R.string.stop_sending : R.string.start_sending);
        });
    }

    @Override
    protected void onDestroy() {
        super.onDestroy();
        instance = null;
    }
}