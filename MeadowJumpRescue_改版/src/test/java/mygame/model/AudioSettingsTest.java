package mygame.model;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/** 音乐设置值对象：默认值、序列化往返、缺省键与非法值校验。 */
class AudioSettingsTest {

    @Test
    void defaultsAreSane() {
        AudioSettings d = AudioSettings.defaults();
        assertEquals("", d.trackFile());
        assertEquals(LoopMode.ALL, d.loopMode());
        assertEquals(70, d.musicVolume());
        assertEquals(85, d.sfxVolume());
        assertFalse(d.muted());
    }

    @Test
    void formatThenParseRoundTrip() throws Exception {
        AudioSettings s = new AudioSettings("许嵩 - 幻听.mp3", LoopMode.SHUFFLE, 55, 100, true);
        assertEquals(s, AudioSettings.parse(s.format()));
    }

    @Test
    void trackNameWithSpacesAndChineseSurvives() throws Exception {
        AudioSettings s = new AudioSettings("AGA - 孤雏.mp3", LoopMode.ONE, 0, 0, false);
        AudioSettings parsed = AudioSettings.parse(s.format());
        assertEquals("AGA - 孤雏.mp3", parsed.trackFile());
        assertEquals(LoopMode.ONE, parsed.loopMode());
        assertEquals(0, parsed.musicVolume());
        assertEquals(0, parsed.sfxVolume());
    }

    @Test
    void missingKeysFallBackToDefaults() throws Exception {
        AudioSettings p = AudioSettings.parse("DEEPREEF 1\nmusic 40\n");
        assertEquals("", p.trackFile());
        assertEquals(LoopMode.ALL, p.loopMode());
        assertEquals(40, p.musicVolume());
        assertEquals(85, p.sfxVolume());
        assertFalse(p.muted());
        // 空 track 行也允许
        assertEquals("", AudioSettings.parse("DEEPREEF 1\ntrack\n").trackFile());
    }

    @Test
    void constructorClampsVolumesAndNulls() {
        AudioSettings s = new AudioSettings(null, null, 150, -10, false);
        assertEquals("", s.trackFile());
        assertEquals(LoopMode.ALL, s.loopMode());
        assertEquals(100, s.musicVolume());
        assertEquals(0, s.sfxVolume());
    }

    @Test
    void parseRejectsBadInput() {
        assertThrows(InvalidSaveFileException.class, () -> AudioSettings.parse(null));
        assertThrows(InvalidSaveFileException.class, () -> AudioSettings.parse(""));
        assertThrows(InvalidSaveFileException.class, () -> AudioSettings.parse("WRONG 1\ntrack a.mp3\n"));
        assertThrows(InvalidSaveFileException.class, () -> AudioSettings.parse("DEEPREEF 1\nmode loop\n"));
        assertThrows(InvalidSaveFileException.class, () -> AudioSettings.parse("DEEPREEF 1\nmusic 101\n"));
        assertThrows(InvalidSaveFileException.class, () -> AudioSettings.parse("DEEPREEF 1\nsfx -1\n"));
        assertThrows(InvalidSaveFileException.class, () -> AudioSettings.parse("DEEPREEF 1\nmusic loud\n"));
        assertThrows(InvalidSaveFileException.class, () -> AudioSettings.parse("DEEPREEF 1\nmuted maybe\n"));
        assertThrows(InvalidSaveFileException.class, () -> AudioSettings.parse("DEEPREEF 1\nvolume 50\n"));
    }

    @Test
    void loopModeCyclesThroughAllThree() {
        assertEquals(LoopMode.ALL, LoopMode.ONE.next());
        assertEquals(LoopMode.SHUFFLE, LoopMode.ALL.next());
        assertEquals(LoopMode.ONE, LoopMode.SHUFFLE.next());
        assertEquals(LoopMode.ONE, LoopMode.fromId("ONE"));
        assertEquals(LoopMode.SHUFFLE, LoopMode.fromId(" shuffle "));
        assertEquals(null, LoopMode.fromId("random"));
        assertEquals("one", LoopMode.ONE.id());
    }

    @Test
    void storeRoundTripAndCorruptQuarantine(@TempDir Path tempDir) throws Exception {
        Path file = tempDir.resolve("audio-settings.txt");
        AudioSettingsStore store = new AudioSettingsStore(file);
        assertEquals(AudioSettings.defaults(), store.loadOrFresh());

        AudioSettings s = new AudioSettings("薛之谦 - 刚刚好.mp3", LoopMode.SHUFFLE, 60, 90, true);
        assertTrue(store.save(s));
        assertEquals(s, store.load());

        // 坏档：隔离为 .corrupt 并通知，返回默认值
        Files.writeString(file, "DEEPREEF 1\nmode ???\n");
        List<String> notes = new ArrayList<>();
        store.setNotifier(notes::add);
        assertEquals(AudioSettings.defaults(), store.loadOrFresh());
        assertFalse(Files.exists(file));
        assertTrue(Files.exists(store.corruptFile()));
        assertEquals(1, notes.size());
    }
}
