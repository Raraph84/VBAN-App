package fr.raraph84.vbanapp;

import android.media.AudioFormat;

import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.charset.StandardCharsets;

public class VbanPacket {
    public static final int HEADER_SIZE = 28;

    public final SampleRate sampleRate;
    public final int samplesPerFrame;
    public final int channels;
    public final BitResolution bitResolution;
    public final Protocol protocol;
    public final Codec codec;
    public final String streamName;
    public final long frameNumber;
    public final byte[] audioData;

    public VbanPacket(SampleRate sampleRate, int samplesPerFrame, int channels, BitResolution bitResolution, Protocol protocol, Codec codec, String streamName, long frameNumber, byte[] audioData) {
        this.sampleRate = sampleRate;
        this.samplesPerFrame = samplesPerFrame;
        this.channels = channels;
        this.bitResolution = bitResolution;
        this.protocol = protocol;
        this.codec = codec;
        this.streamName = streamName;
        this.frameNumber = frameNumber;
        this.audioData = audioData;
    }

    public byte[] serialize() {
        byte[] data = new byte[HEADER_SIZE + audioData.length];
        data[0] = 'V';
        data[1] = 'B';
        data[2] = 'A';
        data[3] = 'N';
        data[4] = (byte) (protocol.value | sampleRate.index);
        data[5] = (byte) (samplesPerFrame - 1);
        data[6] = (byte) (channels - 1);
        data[7] = (byte) (codec.value | bitResolution.index);
        byte[] name = streamName.getBytes(StandardCharsets.US_ASCII);
        System.arraycopy(name, 0, data, 8, Math.min(name.length, 16));
        ByteBuffer.wrap(data, 24, 4).order(ByteOrder.LITTLE_ENDIAN).putInt((int) frameNumber);
        System.arraycopy(audioData, 0, data, HEADER_SIZE, audioData.length);
        return data;
    }

    public static VbanPacket deserialize(byte[] data, int length) {
        if (length < HEADER_SIZE) return null;
        if (data[0] != 'V' || data[1] != 'B' || data[2] != 'A' || data[3] != 'N') return null;

        int formatSr = data[4] & 0xFF;
        Protocol protocol = Protocol.fromValue(formatSr & 0xE0);
        SampleRate sampleRate = SampleRate.fromIndex(formatSr & 0x1F);

        int samplesPerFrame = (data[5] & 0xFF) + 1;
        int channels = (data[6] & 0xFF) + 1;

        int formatBit = data[7] & 0xFF;
        Codec codec = Codec.fromValue(formatBit & 0xF0);
        BitResolution bitResolution = BitResolution.fromIndex(formatBit & 0x07);

        if (protocol == null || sampleRate == null || codec == null || bitResolution == null) return null;

        int nameLength = 0;
        while (nameLength < 16 && data[8 + nameLength] != 0) nameLength++;
        String streamName = new String(data, 8, nameLength, StandardCharsets.US_ASCII);

        long frameNumber = ByteBuffer.wrap(data, 24, 4).order(ByteOrder.LITTLE_ENDIAN).getInt() & 0xFFFFFFFFL;

        int payloadSize = samplesPerFrame * channels * bitResolution.bytesPerSample;
        if (length < HEADER_SIZE + payloadSize) return null;

        byte[] audioData = new byte[payloadSize];
        System.arraycopy(data, HEADER_SIZE, audioData, 0, payloadSize);

        return new VbanPacket(sampleRate, samplesPerFrame, channels, bitResolution, protocol, codec, streamName,
                frameNumber, audioData);
    }

    public enum SampleRate {
        SR_6000(0, 6000), SR_12000(1, 12000), SR_24000(2, 24000), SR_48000(3, 48000), SR_96000(4, 96000),
        SR_192000(5, 192000), SR_384000(6, 384000), SR_8000(7, 8000), SR_16000(8, 16000), SR_32000(9, 32000),
        SR_64000(10, 64000), SR_128000(11, 128000), SR_256000(12, 256000), SR_512000(13, 512000), SR_11025(14, 11025),
        SR_22050(15, 22050), SR_44100(16, 44100), SR_88200(17, 88200), SR_176400(18, 176400), SR_352800(19, 352800),
        SR_705600(20, 705600);

        public final int index;
        public final int hz;

        SampleRate(int index, int hz) {
            this.index = index;
            this.hz = hz;
        }

        public static SampleRate fromIndex(int index) {
            for (SampleRate sr : values()) {
                if (sr.index == index) return sr;
            }
            return null;
        }

        public static SampleRate fromHz(int hz) {
            for (SampleRate sr : values()) {
                if (sr.hz == hz) return sr;
            }
            return null;
        }
    }

    public enum BitResolution {
        INT_8(0, 1, AudioFormat.ENCODING_PCM_8BIT), INT_16(1, 2, AudioFormat.ENCODING_PCM_16BIT), INT_24(2, 3, -1),
        INT_32(3, 4, AudioFormat.ENCODING_PCM_32BIT), FLOAT_32(4, 4, AudioFormat.ENCODING_PCM_FLOAT),
        FLOAT_64(5, 8, -1), INT_12(6, 2, -1), INT_10(7, 2, -1);

        public final int index;
        public final int bytesPerSample;
        public final int androidEncoding;

        BitResolution(int index, int bytesPerSample, int androidEncoding) {
            this.index = index;
            this.bytesPerSample = bytesPerSample;
            this.androidEncoding = androidEncoding;
        }

        public static BitResolution fromIndex(int index) {
            for (BitResolution br : values()) {
                if (br.index == index) return br;
            }
            return null;
        }
    }

    public enum ChannelLayout {
        MONO(1, AudioFormat.CHANNEL_OUT_MONO), STEREO(2, AudioFormat.CHANNEL_OUT_STEREO),
        SURROUND_5_1(6, AudioFormat.CHANNEL_OUT_5POINT1), SURROUND_7_1(8, AudioFormat.CHANNEL_OUT_7POINT1_SURROUND);

        public final int channels;
        public final int androidChannelMask;

        ChannelLayout(int channels, int androidChannelMask) {
            this.channels = channels;
            this.androidChannelMask = androidChannelMask;
        }

        public static ChannelLayout fromChannels(int channels) {
            for (ChannelLayout layout : values()) {
                if (layout.channels == channels) return layout;
            }
            return null;
        }
    }

    public enum Protocol {
        AUDIO(0x00), SERIAL(0x20), TXT(0x40);

        public final int value;

        Protocol(int value) {
            this.value = value;
        }

        public static Protocol fromValue(int value) {
            for (Protocol p : values()) {
                if (p.value == value) return p;
            }
            return null;
        }
    }

    public enum Codec {
        PCM(0x00), VBCA(0x10), VBCV(0x20);

        public final int value;

        Codec(int value) {
            this.value = value;
        }

        public static Codec fromValue(int value) {
            for (Codec c : values()) {
                if (c.value == value) return c;
            }
            return null;
        }
    }
}
