package mygame.audio;

import java.util.Arrays;

/**
 * 立体声交错浮点 PCM 的流式重采样器（线性插值）。
 *
 * <p>把任意常见源采样率（8k–96k）的解码结果统一转成目标采样率（本项目为
 * {@link AudioEngine#SAMPLE_RATE} = 44.1kHz），因此用户之后往 {@code audio/music/}
 * 里新放的 48k / 32k / 22.05k / 8k 等 MP3、WAV 都无需手动转码，播放器会自动处理。
 *
 * <p>使用方式：{@link #setSourceRate(int)} 设定源采样率 → 重复
 * {@link #feed(float[], int)} 追加源采样并 {@link #drain(float[], int, int)} 取出目标采样。
 * 内部只在缓冲区保留“当前位置之前的一帧”作为插值左端点，内存占用恒定。
 */
final class PcmResampler {

    static final int MIN_RATE = 8000;
    static final int MAX_RATE = 96000;

    private final int outRate;
    private int srcRate;
    private double step = 1.0;

    /** 待重采样的源采样（立体声交错，按帧计数）。 */
    private float[] pending = new float[0];
    private int pendingFrames;
    /** 下一次输出取值的源帧位置（相对 pending 首帧，带小数）。 */
    private double srcPos;

    PcmResampler(int outRate) {
        if (outRate <= 0) {
            throw new IllegalArgumentException("output rate must be positive: " + outRate);
        }
        this.outRate = outRate;
    }

    int outRate() {
        return outRate;
    }

    int sourceRate() {
        return srcRate;
    }

    /**
     * 设置源采样率；首次设置或中途变化（极少数文件）时自动更新步长，保持播放不中断。
     *
     * @return false 表示采样率超出支持范围（8k–96k），调用方应按无法解码处理
     */
    boolean setSourceRate(int rate) {
        if (rate < MIN_RATE || rate > MAX_RATE) {
            return false;
        }
        if (rate != srcRate) {
            srcRate = rate;
            step = (double) rate / outRate;
        }
        return true;
    }

    /** 追加一块源采样（立体声交错，{@code frames} 帧）。调用前须已成功设置源采样率。 */
    void feed(float[] stereo, int frames) {
        if (frames <= 0) {
            return;
        }
        int need = (pendingFrames + frames) * 2;
        if (pending.length < need) {
            pending = Arrays.copyOf(pending, Math.max(need, pending.length + pending.length / 2 + 64));
        }
        System.arraycopy(stereo, 0, pending, pendingFrames * 2, frames * 2);
        pendingFrames += frames;
    }

    /** 当前缓冲里是否还有可输出的采样（可能还不够一帧，此时 {@link #drain} 返回 0）。 */
    boolean hasPending() {
        return srcRate != 0 && pendingFrames > 0 && (int) srcPos < pendingFrames;
    }

    /** 等价于 {@code drain(dst, offFrames, maxOutFrames, false)}。 */
    int drain(float[] dst, int offFrames, int maxOutFrames) {
        return drain(dst, offFrames, maxOutFrames, false);
    }

    /**
     * 取出最多 {@code maxOutFrames} 帧重采样后的立体声交错采样，写入
     * {@code dst} 从第 {@code offFrames} 帧开始的位置。
     *
     * @param endOfStream 源数据是否已结束；为 true 时末尾不足一个源帧的部分用最后一个样本保持补齐，
     *                    使输出帧数精确等于 源帧数 × 目标采样率 / 源采样率
     * @return 实际写出的帧数；不足一帧可输出时返回 0（需继续 {@link #feed}，或已结束时表示取尽）
     */
    int drain(float[] dst, int offFrames, int maxOutFrames, boolean endOfStream) {
        if (maxOutFrames <= 0 || !hasPending()) {
            return 0;
        }
        int n = 0;
        while (n < maxOutFrames) {
            if (endOfStream && pendingFrames - srcPos <= 1e-6) {
                break; // 累积步长的浮点误差不应导致末尾多输出一帧
            }
            int i0 = (int) srcPos;
            if (i0 >= pendingFrames) {
                break;
            }
            double frac = srcPos - i0;
            int i1 = frac > 0 ? i0 + 1 : i0;
            if (i1 >= pendingFrames) {
                if (!endOfStream) {
                    break;
                }
                i1 = i0; // 源已结束：末尾保持最后一个样本，避免丢掉最后半个源帧对应的输出
            }
            int a = i0 * 2;
            int b = i1 * 2;
            float l0 = pending[a];
            float l1 = pending[b];
            float r0 = pending[a + 1];
            float r1 = pending[b + 1];
            int o = (offFrames + n) * 2;
            dst[o] = (float) (l0 + (l1 - l0) * frac);
            dst[o + 1] = (float) (r0 + (r1 - r0) * frac);
            n++;
            srcPos += step;
        }
        // 丢弃已经取过的整帧，保留当前位置落在其上的那一帧作为插值左端点
        int drop = (int) srcPos;
        if (drop > pendingFrames - 1) {
            drop = Math.max(0, pendingFrames - 1);
        }
        if (drop > 0) {
            System.arraycopy(pending, drop * 2, pending, 0, (pendingFrames - drop) * 2);
            pendingFrames -= drop;
            srcPos -= drop;
        }
        return n;
    }
}
