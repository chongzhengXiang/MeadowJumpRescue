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

/** 双人闯关进度存档：文本格式、坏档校验、读写往返与坏档隔离（全部在临时目录）。 */
class CoopProgressStoreTest {

    @TempDir
    Path tempDir;

    private static CoopProgress sample() {
        CoopProgress p = new CoopProgress();
        p.recordClear(1, 2, 41.3, 3);
        return p;
    }

    @Test
    void formatWritesMagicAndOnlyClearedLevels() {
        assertEquals("DEEPREEF 1\n", CoopProgressStore.format(new CoopProgress()));
        assertEquals("DEEPREEF 1\nlevel 1 stars 2 time 41.3 crystals 3\n",
                CoopProgressStore.format(sample()));
    }

    @Test
    void formatAndParseRoundTripMultipleLevels() throws Exception {
        CoopProgress p = new CoopProgress();
        p.recordClear(1, 3, 41.3, 4);
        p.recordClear(2, 2, 75.0, 3);
        p.recordClear(5, 1, 120.5, 4);
        p.recordClear(10, 2, 99.9, 4);
        String text = CoopProgressStore.format(p);
        assertTrue(text.contains("level 1 stars 3 time 41.3 crystals 4"));
        assertTrue(text.contains("level 2 stars 2 time 75.0 crystals 3"));
        assertTrue(text.contains("level 5 stars 1 time 120.5 crystals 4"));
        assertTrue(text.contains("level 10 stars 2 time 99.9 crystals 4"));
        assertFalse(text.contains("level 3"));
        CoopProgress back = CoopProgressStore.parse(text);
        assertEquals(3, back.starsOf(1));
        assertEquals(2, back.starsOf(2));
        assertEquals(0, back.starsOf(3));
        assertEquals(1, back.starsOf(5));
        assertEquals(120.5, back.bestTimeOf(5));
        assertEquals(4, back.bestCrystalsOf(5));
        assertEquals(2, back.starsOf(10));
        assertEquals(99.9, back.bestTimeOf(10));
        assertEquals(8, back.totalStars());
        assertEquals(4, back.clearedCount());
    }

    @Test
    void parseRoundTripsFormattedProgress() throws Exception {
        CoopProgress back = CoopProgressStore.parse(CoopProgressStore.format(sample()));
        assertEquals(2, back.starsOf(1));
        assertEquals(41.3, back.bestTimeOf(1));
        assertEquals(3, back.bestCrystalsOf(1));
        assertEquals(0, CoopProgressStore.parse("DEEPREEF 1\n").totalStars());
    }

    @Test
    void parseAcceptsBlankLinesAndSurroundingWhitespace() throws Exception {
        CoopProgress p = CoopProgressStore.parse("  DEEPREEF 1  \n\n level 1 stars 3 time 20.0 crystals 4 \n");
        assertEquals(3, p.starsOf(1));
        assertEquals(20.0, p.bestTimeOf(1));
        assertEquals(4, p.bestCrystalsOf(1));
    }

    @Test
    void parseRejectsBrokenContent() {
        assertThrows(InvalidSaveFileException.class, () -> CoopProgressStore.parse(null));
        assertThrows(InvalidSaveFileException.class, () -> CoopProgressStore.parse(""));
        assertThrows(InvalidSaveFileException.class, () -> CoopProgressStore.parse("   \n\n"));
        assertThrows(InvalidSaveFileException.class, () -> CoopProgressStore.parse("WRONG 1\nlevel 1 stars 2 time 41.3 crystals 3\n"));
        assertThrows(InvalidSaveFileException.class, () -> CoopProgressStore.parse("DEEPREEF 1\nlevel 1 stars 2 time 41.3\n"));
        assertThrows(InvalidSaveFileException.class, () -> CoopProgressStore.parse("DEEPREEF 1\nlevel one stars 2 time 41.3 crystals 3\n"));
        assertThrows(InvalidSaveFileException.class, () -> CoopProgressStore.parse("DEEPREEF 1\nlevel 1 star 2 time 41.3 crystals 3\n"));
        assertThrows(InvalidSaveFileException.class, () -> CoopProgressStore.parse("DEEPREEF 1\nlevel 11 stars 2 time 41.3 crystals 3\n"));
        assertThrows(InvalidSaveFileException.class, () -> CoopProgressStore.parse("DEEPREEF 1\nlevel 0 stars 2 time 41.3 crystals 3\n"));
        assertThrows(InvalidSaveFileException.class, () -> CoopProgressStore.parse("DEEPREEF 1\nlevel 1 stars 4 time 41.3 crystals 3\n"));
        assertThrows(InvalidSaveFileException.class, () -> CoopProgressStore.parse("DEEPREEF 1\nlevel 1 stars -1 time 41.3 crystals 3\n"));
        assertThrows(InvalidSaveFileException.class, () -> CoopProgressStore.parse("DEEPREEF 1\nlevel 1 stars 2 time -1 crystals 3\n"));
        assertThrows(InvalidSaveFileException.class, () -> CoopProgressStore.parse("DEEPREEF 1\nlevel 1 stars 2 time NaN crystals 3\n"));
        assertThrows(InvalidSaveFileException.class, () -> CoopProgressStore.parse("DEEPREEF 1\nlevel 1 stars 2 time 41.3 crystals -3\n"));
        assertThrows(InvalidSaveFileException.class, () -> CoopProgressStore.parse(
                "DEEPREEF 1\nlevel 1 stars 2 time 41.3 crystals 3\nlevel 1 stars 1 time 50.0 crystals 1\n"));
    }

    @Test
    void saveThenLoadRoundTrip() throws Exception {
        CoopProgressStore store = new CoopProgressStore(tempDir.resolve("coop-progress.txt"));
        assertTrue(store.save(sample()));
        assertTrue(Files.exists(store.file()));
        assertEquals("DEEPREEF 1\nlevel 1 stars 2 time 41.3 crystals 3\n",
                Files.readString(store.file()).replace("\r\n", "\n"));
        CoopProgress loaded = store.load();
        assertEquals(2, loaded.starsOf(1));
        assertEquals(41.3, loaded.bestTimeOf(1));
        assertEquals(3, loaded.bestCrystalsOf(1));
    }

    @Test
    void missingFileLoadsAsFreshProgressWithoutNotice() {
        List<String> notes = new ArrayList<>();
        CoopProgressStore store = new CoopProgressStore(tempDir.resolve("missing.txt"));
        store.setNotifier(notes::add);
        CoopProgress p = store.loadOrFresh();
        assertEquals(0, p.totalStars());
        assertTrue(notes.isEmpty());
        assertFalse(Files.exists(store.file()));
    }

    @Test
    void corruptFileIsQuarantinedAndNotifies() throws Exception {
        Path file = tempDir.resolve("coop-progress.txt");
        Files.writeString(file, "DEEPREEF 1\nlevel 1 stars 9 time abc crystals 3\n");
        List<String> notes = new ArrayList<>();
        CoopProgressStore store = new CoopProgressStore(file);
        store.setNotifier(notes::add);

        CoopProgress p = store.loadOrFresh();

        assertEquals(0, p.totalStars());
        assertFalse(Files.exists(file));
        assertTrue(Files.exists(store.corruptFile()));
        assertEquals(1, notes.size());
        assertTrue(notes.get(0).contains("损坏"));
    }

    @Test
    void saveRejectsNullProgress() {
        CoopProgressStore store = new CoopProgressStore(tempDir.resolve("coop-progress.txt"));
        assertFalse(store.save(null));
        assertFalse(Files.exists(store.file()));
    }

    @Test
    void nullNotifierFallsBackToNoOpInsteadOfCrashing() {
        CoopProgressStore store = new CoopProgressStore(tempDir.resolve("coop-progress.txt"));
        store.setNotifier(null);
        Path file = store.file();
        try {
            Files.writeString(file, "broken\n");
        } catch (Exception e) {
            throw new AssertionError(e);
        }
        assertEquals(0, store.loadOrFresh().totalStars());
        assertTrue(Files.exists(store.corruptFile()));
    }
}
