package mygame.audio;

import java.io.BufferedInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import javazoom.jl.decoder.Bitstream;
import javazoom.jl.decoder.BitstreamException;
import javazoom.jl.decoder.Decoder;
import javazoom.jl.decoder.DecoderException;
import javazoom.jl.decoder.Header;
import javazoom.jl.decoder.SampleBuffer;

/**
 * 基于 JLayer 的 MP3 流式解码（不把整首歌读进内存）。
 *
 * <p>支持任意常见采样率（44.1k / 48k / 32k / 22.05k / 8k 等）与单/双声道：
 * 用 {@link PcmResampler} 把解码结果自动重采样到 {@link AudioEngine#SAMPLE_RATE}，
 * 所以新下载的 MP3 直接放进歌单即可播放，无需手动转码。
 */
final class Mp3Stream implements MusicStream {

    /** 每次最多产出的重采样帧数（约 93ms）。 */
    private static final int OUT_FRAMES = 4096;

    private final Bitstream bitstream;
    private final Decoder decoder = new Decoder();
    private final PcmResampler resampler = new PcmResampler(AudioEngine.SAMPLE_RATE);

    /** 当前 JLayer 帧解出的源采样（立体声交错）。 */
    private float[] srcBuf = new float[1152 * 2];

    /** 已重采样好的输出块（44.1kHz 立体声交错）。 */
    private final float[] chunk = new float[OUT_FRAMES * 2];
    private int chunkPos;
    private int chunkLen;
    private boolean eof;

    Mp3Stream(Path path) throws IOException {
        InputStream in = new BufferedInputStream(Files.newInputStream(path), 64 * 1024);
        try {
            this.bitstream = new Bitstream(in);
        } catch (RuntimeException e) {
            in.close();
            throw new IOException("无法打开 MP3 比特流: " + e.getMessage(), e);
        }
    }

    @Override
    public int read(float[] outStereo) {
        int wantFrames = outStereo.length / 2;
        int produced = 0;
        while (produced < wantFrames) {
            if (chunkPos >= chunkLen) {
                if (!fillChunk()) {
                    break;
                }
            }
            int n = Math.min(wantFrames - produced, chunkLen - chunkPos);
            System.arraycopy(chunk, chunkPos * 2, outStereo, produced * 2, n * 2);
            chunkPos += n;
            produced += n;
        }
        return produced;
    }

    /**
     * 准备下一块输出：先从重采样器取；不够时再解下一帧源数据喂给它。
     *
     * @return 是否产出了至少一帧
     */
    private boolean fillChunk() {
        while (true) {
            int n = resampler.drain(chunk, 0, OUT_FRAMES, eof);
            if (n > 0) {
                chunkPos = 0;
                chunkLen = n;
                return true;
            }
            if (eof) {
                return false; // 源数据结束且末尾残余也已输出完
            }
            if (!decodeNextSourceFrame()) {
                eof = true; // 下一轮以 endOfStream=true 收尾
            }
        }
    }

    /** 解一帧源数据并喂给重采样器。返回是否喂入了采样。 */
    private boolean decodeNextSourceFrame() {
        while (!eof) {
            Header header;
            try {
                header = bitstream.readFrame();
            } catch (BitstreamException e) {
                eof = true;
                return false;
            }
            if (header == null) {
                eof = true;
                return false;
            }
            try {
                SampleBuffer sb = (SampleBuffer) decoder.decodeFrame(header, bitstream);
                int ch = sb.getChannelCount();
                int sr = sb.getSampleFrequency();
                if ((ch != 1 && ch != 2) || !resampler.setSourceRate(sr)) {
                    eof = true;
                    return false;
                }
                short[] b = sb.getBuffer();
                int samples = sb.getBufferLength();
                int frames = samples / ch;
                if (frames <= 0) {
                    return false;
                }
                if (srcBuf.length < frames * 2) {
                    srcBuf = new float[frames * 2];
                }
                for (int i = 0; i < frames; i++) {
                    float l = b[i * ch] / 32768f;
                    float r = ch > 1 ? b[i * ch + 1] / 32768f : l;
                    srcBuf[i * 2] = l;
                    srcBuf[i * 2 + 1] = r;
                }
                resampler.feed(srcBuf, frames);
                return true;
            } catch (DecoderException | RuntimeException e) {
                eof = true;
                return false;
            } finally {
                try {
                    bitstream.closeFrame();
                } catch (Exception ignored) {
                    // 关帧失败不影响已读出的数据
                }
            }
        }
        return false;
    }

    @Override
    public void close() {
        eof = true;
        try {
            bitstream.close();
        } catch (Exception ignored) {
            // 忽略关闭异常
        }
    }
}
