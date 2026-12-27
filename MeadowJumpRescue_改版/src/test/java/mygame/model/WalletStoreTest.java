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

/** 金币账本存档：解析校验、读写往返、坏档隔离与通知注入（全部在临时目录，不污染工程根目录）。 */
class WalletStoreTest {

    @TempDir
    Path tempDir;

    @Test
    void parseAcceptsWellFormedSave() throws Exception {
        assertEquals(1280, WalletStore.parse("DEEPREEF 1\n1280\n"));
        assertEquals(0, WalletStore.parse("  DEEPREEF 1 \n\n 0 "));
    }

    @Test
    void parseRejectsBrokenContent() {
        assertThrows(InvalidSaveFileException.class, () -> WalletStore.parse(null));
        assertThrows(InvalidSaveFileException.class, () -> WalletStore.parse(""));
        assertThrows(InvalidSaveFileException.class, () -> WalletStore.parse("WRONG 1\n10\n"));
        assertThrows(InvalidSaveFileException.class, () -> WalletStore.parse("DEEPREEF 1\n"));
        assertThrows(InvalidSaveFileException.class, () -> WalletStore.parse("DEEPREEF 1\nabc\n"));
        assertThrows(InvalidSaveFileException.class, () -> WalletStore.parse("DEEPREEF 1\n-5\n"));
        assertThrows(InvalidSaveFileException.class, () -> WalletStore.parse("DEEPREEF 1\n10\n20\n"));
    }

    @Test
    void saveThenLoadRoundTrip() throws Exception {
        WalletStore store = new WalletStore(tempDir.resolve("coins.txt"));
        assertTrue(store.save(320));
        assertEquals(320, store.load());
        assertTrue(Files.exists(store.file()));
        assertEquals("DEEPREEF 1\n320\n", Files.readString(store.file()).replace("\r\n", "\n"));
    }

    @Test
    void negativeBalanceIsClampedToZeroOnSave() throws Exception {
        WalletStore store = new WalletStore(tempDir.resolve("coins.txt"));
        assertTrue(store.save(-9));
        assertEquals(0, store.load());
    }

    @Test
    void missingFileLoadsAsZeroWithoutNotice() {
        List<String> notes = new ArrayList<>();
        WalletStore store = new WalletStore(tempDir.resolve("missing.txt"));
        store.setNotifier(notes::add);
        assertEquals(0, store.loadOrFresh());
        assertTrue(notes.isEmpty());
        assertFalse(Files.exists(store.file()));
    }

    @Test
    void corruptFileIsQuarantinedAndNotifies() throws Exception {
        Path file = tempDir.resolve("coins.txt");
        Files.writeString(file, "DEEPREEF 1\nnot-a-number\n");
        List<String> notes = new ArrayList<>();
        WalletStore store = new WalletStore(file);
        store.setNotifier(notes::add);

        assertEquals(0, store.loadOrFresh());
        assertFalse(Files.exists(file));
        assertTrue(Files.exists(store.corruptFile()));
        assertEquals(1, notes.size());
    }
}
