package mygame.model;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/**
 * HighScoreStore 测试：解析校验、读写往返、坏档隔离与通知注入。
 * 使用 @TempDir，不会在工程根目录写出 highscore.txt。
 */
class HighScoreStoreTest {

    @TempDir
    Path tempDir;

    @Test
    void parseAcceptsWellFormedSave() throws Exception {
        assertEquals(120, HighScoreStore.parse("DEEPREEF 1\n120\n"));
        assertEquals(0, HighScoreStore.parse("  DEEPREEF 1  \n\n 0 "));
    }

    @Test
    void parseRejectsWrongMagic() {
        assertThrows(InvalidSaveFileException.class,
                () -> HighScoreStore.parse("WRONG 1\n120\n"));
    }

    @Test
    void parseRejectsNonNumericScore() {
        assertThrows(InvalidSaveFileException.class,
                () -> HighScoreStore.parse("DEEPREEF 1\nabc\n"));
    }

    @Test
    void parseRejectsNegativeScore() {
        assertThrows(InvalidSaveFileException.class,
                () -> HighScoreStore.parse("DEEPREEF 1\n-5\n"));
    }

    @Test
    void parseRejectsMissingScoreAndExtraLines() {
        assertThrows(InvalidSaveFileException.class,
                () -> HighScoreStore.parse("DEEPREEF 1\n"));
        assertThrows(InvalidSaveFileException.class,
                () -> HighScoreStore.parse("DEEPREEF 1\n10\n20\n"));
        assertThrows(InvalidSaveFileException.class,
                () -> HighScoreStore.parse(null));
    }

    @Test
    void saveThenLoadRoundTrip() throws Exception {
        HighScoreStore store = new HighScoreStore(tempDir.resolve("highscore.txt"));
        store.saveQuietly(250);
        assertEquals(250, store.load());
        assertTrue(Files.exists(store.file()));
    }

    @Test
    void loadOrFreshMissingFileReturnsZero() {
        HighScoreStore store = new HighScoreStore(tempDir.resolve("absent.txt"));
        assertEquals(0, store.loadOrFresh());
    }

    @Test
    void loadOrFreshQuarantinesBrokenSaveAndNotifies() throws IOException {
        Path file = tempDir.resolve("highscore.txt");
        Files.writeString(file, "garbage", StandardCharsets.UTF_8);
        HighScoreStore store = new HighScoreStore(file);
        List<String> notices = new ArrayList<>();
        store.setNotifier(notices::add);

        assertEquals(0, store.loadOrFresh());
        assertFalse(Files.exists(file));
        assertTrue(Files.exists(tempDir.resolve("highscore.txt.corrupt")));
        assertEquals(1, notices.size());
        assertTrue(notices.get(0).toLowerCase().contains("could not be read"));
    }
}
