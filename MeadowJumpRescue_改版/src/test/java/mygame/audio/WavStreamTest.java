package mygame.audio;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.file.Files;
import java.nio.file.Path;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/** WAV 歌曲流：任意常见采样率的 16-bit PCM 都能自动重采样到 44.1kHz，不支持的格式明确拒绝。 */
class WavStreamTest {

    @Test
    void wavAtAnyCommonRateIsResampledTo44100(@TempDir Path dir) throws Exception {
        int[] rates = {8000, 22050, 32000, 48000, 96000};
        for (int rate : rates) {
            Path f = dir.resolve("tone-" + rate + ".wav");
            Files.write(f, wav(rate, 2, 16, 0.5, 440.0));
            float[] pcm = new float[2048 * 2];
            int frames = 0;
            int crossings = 0;
            float peak = 0;
            float prev = 0;
            try (WavStream s = new WavStream(f)) {
                int n;
                while ((n = s.read(pcm)) > 0) {
                    for (int i = 0; i < n; i++) {
                        float l = pcm[i * 2];
                        float r = pcm[i * 2 + 1];
                        assertEquals(l, r, 1e-5f, "双声道应一致");
                        assertTrue(Float.isFinite(l), "不应有 NaN/Infinity");
                        if (frames > 0 && prev < 0 && l >= 0) {
                            crossings++;
                        }
                        peak = Math.max(peak, Math.abs(l));
                        prev = l;
                        frames++;
                    }
                }
            }
            assertEquals(0.5 * AudioEngine.SAMPLE_RATE, frames, 0.01, rate + "Hz WAV 重采样后时长应为 0.5 秒");
            assertEquals(0.5, peak, 0.02, rate + "Hz WAV 峰值应保持约 0.5");
            assertEquals(440.0, crossings / 0.5, 6.0, rate + "Hz WAV 音高应保持约 440Hz");
        }
    }

    @Test
    void wavMonoAt44100StillPassesThrough(@TempDir Path dir) throws Exception {
        Path f = dir.resolve("mono-44100.wav");
        Files.write(f, wav(44100, 1, 16, 0.25, 300.0));
        try (WavStream s = new WavStream(f)) {
            float[] pcm = new float[4096 * 2];
            int total = 0;
            float peak = 0;
            int n;
            while ((n = s.read(pcm)) > 0) {
                for (int i = 0; i < n; i++) {
                    assertEquals(pcm[i * 2], pcm[i * 2 + 1], 0f, "单声道应复制到左右声道");
                    peak = Math.max(peak, Math.abs(pcm[i * 2]));
                }
                total += n;
            }
            assertEquals(11025, total, 0.01, "0.25 秒 44.1kHz 应正好 11025 帧");
            assertEquals(0.5, peak, 0.02);
        }
    }

    @Test
    void unsupportedWavFormatIsRejected(@TempDir Path dir) throws Exception {
        Path eightBit = dir.resolve("8bit.wav");
        Files.write(eightBit, wav(48000, 2, 8, 0.1, 440.0));
        assertThrows(IOException.class, () -> new WavStream(eightBit));

        Path tooHigh = dir.resolve("192k.wav");
        Files.write(tooHigh, wav(192000, 2, 16, 0.1, 440.0));
        assertThrows(IOException.class, () -> new WavStream(tooHigh));

        Path junk = dir.resolve("junk.wav");
        Files.writeString(junk, "not a wave file at all, just some text padding to be long enough");
        assertThrows(IOException.class, () -> new WavStream(junk));
    }

    /** 生成一段 16-bit PCM WAV（正弦波，双声道时左右相同）。 */
    private static byte[] wav(int rate, int channels, int bits, double seconds, double toneHz) {
        int frames = (int) Math.round(rate * seconds);
        int bytesPerSample = Math.max(1, bits / 8);
        int dataLen = frames * channels * bytesPerSample;
        ByteBuffer bb = ByteBuffer.allocate(44 + dataLen).order(ByteOrder.LITTLE_ENDIAN);
        bb.put("RIFF".getBytes()).putInt(36 + dataLen).put("WAVE".getBytes());
        bb.put("fmt ".getBytes()).putInt(16).putShort((short) 1).putShort((short) channels)
                .putInt(rate).putInt(rate * channels * bytesPerSample)
                .putShort((short) (channels * bytesPerSample)).putShort((short) bits);
        bb.put("data".getBytes()).putInt(dataLen);
        for (int i = 0; i < frames; i++) {
            double v = 0.5 * Math.sin(2 * Math.PI * toneHz * i / rate);
            for (int c = 0; c < channels; c++) {
                if (bits == 16) {
                    bb.putShort((short) Math.round(v * 32767));
                } else {
                    bb.put((byte) Math.round(v * 127 + 128));
                }
            }
        }
        ByteArrayOutputStream bo = new ByteArrayOutputStream();
        bo.write(bb.array(), 0, bb.position());
        return bo.toByteArray();
    }
}
