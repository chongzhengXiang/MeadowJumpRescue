package mygame.audio;

import java.io.IOException;
import java.io.RandomAccessFile;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;

/**
 * 外部 WAV 歌曲的流式读取（PCM 16-bit 单/双声道，任意常见采样率 8k–96k）。
 *
 * <p>来源采样率不是 44.1kHz 时由 {@link PcmResampler} 自动重采样到
 * {@link AudioEngine#SAMPLE_RATE}，用户把自备 .wav 放进 {@code audio/music/} 即可播放；
 * 不满足格式（非 PCM16、采样率超范围等）抛 {@link IOException} 由播放器跳过。
 */
final class WavStream implements MusicStream {

    /** 每次从文件读入的源帧上限。 */
    private static final int SRC_CHUNK_FRAMES = 4096;

    private final RandomAccessFile raf;
    private final int channels;
    private final long dataStart;
    private final long dataEnd;
    private long pos;
    private final byte[] buf = new byte[8192];
    private final PcmResampler resampler = new PcmResampler(AudioEngine.SAMPLE_RATE);
    private float[] srcFrames = new float[0];
    private boolean ended;

    WavStream(Path path) throws IOException {
        RandomAccessFile f = new RandomAccessFile(path.toFile(), "r");
        try {
            long len = f.length();
            if (len < 44) {
                throw new IOException("WAV 文件过短");
            }
            byte[] riff = new byte[12];
            f.readFully(riff);
            if (!"RIFF".equals(ascii(riff, 0)) || !"WAVE".equals(ascii(riff, 8))) {
                throw new IOException("不是 RIFF/WAVE 文件");
            }
            int fmt = -1, ch = 0, rate = 0, bits = 0;
            long dStart = -1, dLen = 0;
            long p = 12;
            byte[] head = new byte[8];
            while (p + 8 <= len) {
                f.seek(p);
                f.readFully(head);
                String id = ascii(head, 0);
                long size = le32(head, 4) & 0xffffffffL;
                long body = p + 8;
                if ("fmt ".equals(id)) {
                    if (size < 16 || body + 16 > len) {
                        throw new IOException("fmt 块不完整");
                    }
                    byte[] b = new byte[16];
                    f.readFully(b);
                    fmt = le16(b, 0);
                    ch = le16(b, 2);
                    rate = le32(b, 4);
                    bits = le16(b, 14);
                } else if ("data".equals(id)) {
                    dStart = body;
                    dLen = Math.min(size, len - body);
                    break;
                }
                p = body + size + (size & 1L);
            }
            if (fmt != 1 || bits != 16 || rate < PcmResampler.MIN_RATE || rate > PcmResampler.MAX_RATE
                    || (ch != 1 && ch != 2) || dStart < 0) {
                throw new IOException("仅支持 16-bit PCM 单/双声道、采样率 8k–96kHz 的 WAV");
            }
            resampler.setSourceRate(rate);
            this.raf = f;
            this.channels = ch;
            this.dataStart = dStart;
            this.dataEnd = dStart + (dLen - dLen % (ch * 2L));
            this.pos = dStart;
        } catch (IOException | RuntimeException e) {
            try {
                f.close();
            } catch (IOException ignored) {
                // 忽略
            }
            throw e instanceof IOException io ? io : new IOException(e);
        }
    }

    @Override
    public int read(float[] outStereo) {
        int wantFrames = outStereo.length / 2;
        int produced = 0;
        while (produced < wantFrames) {
            int n = resampler.drain(outStereo, produced, wantFrames - produced, ended);
            produced += n;
            if (produced >= wantFrames) {
                break;
            }
            if (!ended && !pumpSource()) {
                ended = true; // 下一轮以 endOfStream=true 收尾
            } else if (ended && n == 0) {
                break;
            }
        }
        return produced;
    }

    /** 从文件读一段 PCM 并喂给重采样器；返回是否喂入了数据。 */
    private boolean pumpSource() {
        if (ended) {
            return false;
        }
        long remain = dataEnd - pos;
        int frameBytes = channels * 2;
        int frames = (int) Math.min(SRC_CHUNK_FRAMES, remain / frameBytes);
        if (frames <= 0) {
            ended = true;
            return false;
        }
        int need = frames * frameBytes;
        byte[] rb = need <= buf.length ? buf : new byte[need];
        try {
            raf.seek(pos);
            raf.readFully(rb, 0, need);
        } catch (IOException e) {
            ended = true;
            return false;
        }
        pos += need;
        if (srcFrames.length < frames * 2) {
            srcFrames = new float[frames * 2];
        }
        for (int i = 0; i < frames; i++) {
            int off = i * frameBytes;
            float l = (short) ((rb[off] & 0xff) | ((rb[off + 1] & 0xff) << 8)) / 32768f;
            float r = channels == 2
                    ? (short) ((rb[off + 2] & 0xff) | ((rb[off + 3] & 0xff) << 8)) / 32768f
                    : l;
            srcFrames[i * 2] = l;
            srcFrames[i * 2 + 1] = r;
        }
        resampler.feed(srcFrames, frames);
        return true;
    }

    @Override
    public void close() {
        ended = true;
        try {
            raf.close();
        } catch (IOException ignored) {
            // 忽略
        }
    }

    private static String ascii(byte[] b, int off) {
        return new String(b, off, 4, StandardCharsets.ISO_8859_1);
    }

    private static int le16(byte[] b, int off) {
        return (b[off] & 0xff) | ((b[off + 1] & 0xff) << 8);
    }

    private static int le32(byte[] b, int off) {
        return (b[off] & 0xff) | ((b[off + 1] & 0xff) << 8)
                | ((b[off + 2] & 0xff) << 16) | ((b[off + 3] & 0xff) << 24);
    }
}
