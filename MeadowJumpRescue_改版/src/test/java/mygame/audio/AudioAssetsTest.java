package mygame.audio;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/** 音频资源与歌单扫描：14 个音效都能从类路径解出非空 PCM；歌单只收 mp3 / wav 并按文件名排序。 */
class AudioAssetsTest {

    @Test
    void everySoundIdResolvesToPlayableMonoPcm() throws Exception {
        assertEquals(14, SoundId.values().length);
        for (SoundId id : SoundId.values()) {
            try (InputStream in = AudioAssetsTest.class.getResourceAsStream(id.resourcePath())) {
                assertNotNull(in, "缺少音效资源: " + id.resourcePath());
                short[] pcm = WavCodec.decodeMono(in.readAllBytes());
                assertTrue(pcm.length > 1000, "音效过短: " + id);
                // 44.1kHz 下最长不超过 3 秒，避免误放了整首歌
                assertTrue(pcm.length < AudioEngine.SAMPLE_RATE * 3, "音效过长: " + id);
            }
        }
    }

    @Test
    void libraryScansOnlyMp3AndWavSortedByFileName(@TempDir Path dir) throws Exception {
        Files.write(dir.resolve("b - 第二首.wav"), new byte[]{1});
        Files.write(dir.resolve("a - 第一首.MP3"), new byte[]{1});
        Files.write(dir.resolve("cover.png"), new byte[]{1});
        Files.write(dir.resolve("notes.txt"), new byte[]{1});
        Files.createDirectory(dir.resolve("subdir.mp3")); // 目录不算

        List<MusicTrack> tracks = MusicLibrary.scan(dir);
        assertEquals(2, tracks.size());
        assertEquals("a - 第一首", tracks.get(0).title());
        assertEquals("a - 第一首.MP3", tracks.get(0).fileName());
        assertEquals("b - 第二首", tracks.get(1).title());
    }

    @Test
    void libraryReturnsEmptyWhenDirectoryMissing(@TempDir Path dir) {
        assertTrue(MusicLibrary.scan(dir.resolve("nope")).isEmpty());
        assertTrue(MusicLibrary.scan(null).isEmpty());
    }

    @Test
    void titleStripsOnlyLastExtension() {
        assertEquals("许嵩 - 多余的解释 (1)", MusicLibrary.titleOf(Path.of("audio/music/许嵩 - 多余的解释 (1).mp3")));
        assertEquals("noext", MusicLibrary.titleOf(Path.of("noext")));
    }

    @Test
    void projectSongFolderContainsPlayableMp3() throws Exception {
        Path dir = Path.of("audio", "music");
        if (!Files.isDirectory(dir)) {
            return; // 未复制歌单的干净检出跳过
        }
        List<MusicTrack> tracks = MusicLibrary.scan(dir);
        // 自带歌单 11 首；玩家之后可能自行追加歌曲，因此只要求不少于 11 首
        assertTrue(tracks.size() >= 11, "歌单至少应包含自带的 11 首，实际 " + tracks.size());
        // 用 Mp3Stream 真正打开并解码第一段，确认不是空文件 / 伪 mp3。
        // 重采样已支持 48kHz 等非 44.1kHz 文件，因此目录里每一首都应可解码（不再放行坏文件）。
        List<String> broken = new ArrayList<>();
        for (MusicTrack t : tracks) {
            try (MusicStream s = new Mp3Stream(t.path())) {
                float[] buf = new float[4096 * 2];
                int got = s.read(buf);
                boolean ok = got > 0;
                for (int i = 0; ok && i < got * 2; i++) {
                    if (!Float.isFinite(buf[i])) {
                        ok = false;
                    }
                }
                if (!ok) {
                    broken.add(t.fileName());
                }
            } catch (IOException e) {
                broken.add(t.fileName());
            }
        }
        assertTrue(broken.isEmpty(), "以下歌曲无法解码: " + broken);
    }

    @Test
    void fortyEightKhzSongIsResampledTo44100AndPlaysThrough() throws Exception {
        Path song = Path.of("audio", "music", "江辰 - 伞.mp3");
        if (!Files.exists(song)) {
            return; // 干净检出可能没带歌单
        }
        // 该文件实际是 48kHz / 320kbps（旧实现只认 44.1kHz，会把它当成空曲直接跳过）
        long frames;
        double peak = 0;
        try (MusicStream s = new Mp3Stream(song)) {
            float[] buf = new float[4096 * 2];
            int got = s.read(buf);
            assertEquals(4096, got, "首块应能读满 4096 帧");
            for (int i = 0; i < got * 2; i++) {
                assertTrue(Float.isFinite(buf[i]), "解码样本不应出现 NaN/Infinity");
                peak = Math.max(peak, Math.abs(buf[i]));
            }
            frames = got;
            int n;
            while ((n = s.read(buf)) > 0) {
                frames += n;
                for (int i = 0; i < n * 2; i++) {
                    assertTrue(Float.isFinite(buf[i]), "解码样本不应出现 NaN/Infinity");
                    peak = Math.max(peak, Math.abs(buf[i]));
                }
            }
        }
        // 开头几帧可能是淡入静音，按整首峰值判断“确实有声音”
        assertTrue(peak > 0.05, "整首解码应含有实际音频能量，峰值为 " + peak);
        // 整首约 209 秒；若未重采样而按 48k 直接当 44.1k 播放，时长会虚增到约 227.6 秒
        double seconds = frames / (double) AudioEngine.SAMPLE_RATE;
        assertTrue(seconds > 195 && seconds < 222, "重采样后时长应约 209 秒，实际 " + seconds);
    }
}
