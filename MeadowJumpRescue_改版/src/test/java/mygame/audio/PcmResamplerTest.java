package mygame.audio;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Arrays;
import org.junit.jupiter.api.Test;

/**
 * 自动重采样器测试：确保以后新下载的任意常见采样率 MP3 / WAV 都能被自动转换到 44.1kHz，
 * 长度、音高、音量正确，且分块输出之间没有跳变（爆音）。
 */
class PcmResamplerTest {

    private static final int OUT_RATE = AudioEngine.SAMPLE_RATE;

    @Test
    void passThroughAtSameRateIsBitExact() {
        PcmResampler r = new PcmResampler(OUT_RATE);
        assertTrue(r.setSourceRate(OUT_RATE));
        float[] src = new float[2000 * 2];
        for (int i = 0; i < 2000; i++) {
            src[i * 2] = (float) Math.sin(i * 0.07);
            src[i * 2 + 1] = (float) Math.cos(i * 0.05);
        }
        r.feed(src, 2000);
        float[] out = new float[2000 * 2];
        assertEquals(2000, drainAll(r, out, 2000), "同采样率应一帧不少");
        for (int i = 0; i < out.length; i++) {
            assertEquals(src[i], out[i], 0f, "44.1k→44.1k 应逐样本直通不改变波形");
        }
    }

    @Test
    void resamplesAllCommonRatesWithCorrectLengthPitchAndNoClicks() {
        int[] rates = {8000, 11025, 16000, 22050, 32000, 44100, 48000, 96000};
        double toneHz = 440.0;
        for (int rate : rates) {
            PcmResampler r = new PcmResampler(OUT_RATE);
            assertTrue(r.setSourceRate(rate), "应支持采样率 " + rate);
            int srcFrames = rate / 2; // 0.5 秒
            float[] src = new float[srcFrames * 2];
            for (int i = 0; i < srcFrames; i++) {
                float v = (float) (0.5 * Math.sin(2 * Math.PI * toneHz * i / rate));
                src[i * 2] = v;
                src[i * 2 + 1] = v;
            }
            // 故意用不均匀的块大小喂入、用不整齐的输出块大小取出，模拟真实流式读取
            float[] out = new float[(srcFrames * OUT_RATE / rate + 16) * 2 * 2];
            int outFrames = 0;
            int inPos = 0;
            int[] chunkPattern = {333, 576, 1152, 700};
            int pi = 0;
            while (inPos < srcFrames) {
                int take = Math.min(chunkPattern[pi++ % chunkPattern.length], srcFrames - inPos);
                r.feed(Arrays.copyOfRange(src, inPos * 2, (inPos + take) * 2), take);
                inPos += take;
                int n;
                while ((n = r.drain(out, outFrames, 1 + (pi * 97) % 500)) > 0) {
                    outFrames += n;
                }
            }
            while (true) {
                int n = r.drain(out, outFrames, 4096, true);
                if (n <= 0) {
                    break;
                }
                outFrames += n;
            }
            double expected = srcFrames * (double) OUT_RATE / rate;
            assertEquals(expected, outFrames, 0.001, rate + "Hz 重采样后帧数应精确等于时长×44100");

            // 声道一致、音量正确、音高正确（按过零点估算）
            float peak = 0;
            int crossings = 0;
            boolean leftSilent = true;
            for (int i = 0; i < outFrames; i++) {
                assertEquals(out[i * 2], out[i * 2 + 1], 1e-5f, "左右声道应一致");
                float v = out[i * 2];
                assertTrue(Float.isFinite(v), "不应有 NaN/Infinity");
                peak = Math.max(peak, Math.abs(v));
                if (i > 0) {
                    float prev = out[(i - 1) * 2];
                    if (prev < 0 && v >= 0) {
                        crossings++;
                    }
                    if (Math.abs(v) > 1e-3f) {
                        leftSilent = false;
                    }
                    // 相邻样本差不超过正弦最大斜率太多，否则说明块边界有跳变/爆音
                    double maxSlope = 0.5 * 2 * Math.PI * toneHz / OUT_RATE;
                    assertTrue(Math.abs(v - prev) <= maxSlope * 1.6 + 1e-4,
                            rate + "Hz 输出在样本 " + i + " 处出现异常跳变: " + prev + " → " + v);
                }
            }
            assertFalse(leftSilent, "输出不能是静音");
            assertEquals(0.5, peak, 0.02, rate + "Hz 重采样后峰值应保持约 0.5");
            double measuredHz = crossings / 0.5;
            assertEquals(toneHz, measuredHz, 6.0, rate + "Hz 重采样后音高应保持约 440Hz");
        }
    }

    @Test
    void rejectsUnsupportedRatesAndTracksSourceRateChanges() {
        PcmResampler r = new PcmResampler(OUT_RATE);
        assertFalse(r.setSourceRate(4000));
        assertFalse(r.setSourceRate(7999));
        assertFalse(r.setSourceRate(192000));
        assertEquals(0, r.sourceRate(), "非法采样率不应改变当前源采样率");
        assertEquals(0, r.drain(new float[64], 0, 32), "没有数据时取不出采样");

        assertTrue(r.setSourceRate(44100));
        assertEquals(44100, r.sourceRate());
        assertTrue(r.setSourceRate(48000), "文件内采样率变化时应接受并跟随");
        assertEquals(48000, r.sourceRate());
        assertTrue(r.setSourceRate(44100));

        assertThrows(IllegalArgumentException.class, () -> new PcmResampler(0));
    }

    /** 不换输出数组、循环取尽当前缓冲。 */
    private static int drainAll(PcmResampler r, float[] out, int maxFrames) {
        int total = 0;
        int n;
        while ((n = r.drain(out, total, maxFrames - total)) > 0) {
            total += n;
            if (total >= maxFrames) {
                break;
            }
        }
        return total;
    }
}
