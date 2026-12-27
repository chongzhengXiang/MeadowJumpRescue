package mygame.audio;

import java.io.IOException;
import java.nio.charset.StandardCharsets;

/**
 * 极简 WAV 解码：把 44.1kHz / 16-bit PCM 的 WAV 字节数组解成单声道 short[]（音效一次性载入内存用）。
 * 双声道按左右平均降混；不支持的格式抛 {@link IOException}。
 */
final class WavCodec {

    private WavCodec() {
    }

    static short[] decodeMono(byte[] data) throws IOException {
        if (data == null || data.length < 44) {
            throw new IOException("WAV 数据过短");
        }
        if (!"RIFF".equals(ascii(data, 0)) || !"WAVE".equals(ascii(data, 8))) {
            throw new IOException("不是 RIFF/WAVE 文件");
        }
        int format = -1, channels = 0, rate = 0, bits = 0;
        int dataOff = -1, dataLen = 0;
        int pos = 12;
        while (pos + 8 <= data.length) {
            String id = ascii(data, pos);
            long size = le32(data, pos + 4) & 0xffffffffL;
            int body = pos + 8;
            if ("fmt ".equals(id)) {
                if (size < 16 || body + 16 > data.length) {
                    throw new IOException("fmt 块不完整");
                }
                format = le16(data, body);
                channels = le16(data, body + 2);
                rate = le32(data, body + 4);
                bits = le16(data, body + 14);
            } else if ("data".equals(id)) {
                dataOff = body;
                dataLen = (int) Math.min(size, data.length - body);
                break;
            }
            long next = body + size + (size & 1L);
            if (next <= pos || next > data.length) {
                break;
            }
            pos = (int) next;
        }
        if (format != 1 || bits != 16 || rate != AudioEngine.SAMPLE_RATE
                || (channels != 1 && channels != 2) || dataOff < 0) {
            throw new IOException("仅支持 44.1kHz 16-bit PCM 单/双声道 WAV（format=" + format
                    + ", bits=" + bits + ", rate=" + rate + ", ch=" + channels + "）");
        }
        int frameBytes = channels * 2;
        int frames = dataLen / frameBytes;
        short[] out = new short[frames];
        for (int i = 0; i < frames; i++) {
            int off = dataOff + i * frameBytes;
            int l = (short) le16(data, off);
            if (channels == 1) {
                out[i] = (short) l;
            } else {
                int r = (short) le16(data, off + 2);
                out[i] = (short) ((l + r) / 2);
            }
        }
        return out;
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
