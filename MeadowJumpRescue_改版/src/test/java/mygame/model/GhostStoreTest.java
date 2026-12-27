package mygame.model;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Base64;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/**
 * 幽灵存档测试：位打包往返、解析校验、坏档隔离、按模式 / 关卡分文件归档。
 * 全部使用 @TempDir，不会在工程根目录写出 ghost-*.txt。
 */
class GhostStoreTest {

    @TempDir
    Path tempDir;

    private static GhostTrace traceOf(GhostTrace.Sample... samples) {
        return GhostTrace.of(List.of(samples));
    }

    private static GhostTrace.Sample s(int x, int y, int pose, boolean facing) {
        return new GhostTrace.Sample(x, y, pose, facing);
    }

    /** 手工拼一帧载荷（用于构造越界等非法数据）。 */
    private static String payload(int x, int y, int pose, boolean facing) {
        int v = (x & 0x3FF) | ((y & 0x3FF) << 10) | ((pose & 0x3) << 20) | ((facing ? 1 : 0) << 22);
        return Base64.getEncoder().encodeToString(new byte[]{(byte) (v & 0xFF), (byte) ((v >> 8) & 0xFF), (byte) ((v >> 16) & 0xFF)});
    }

    // ===================== 编码 / 解析 =====================

    @Test
    void formatThenParseRoundTripsAllFields() throws Exception {
        GhostTrace original = traceOf(
                s(0, 0, 0, false),
                s(768, 492, 3, true),
                s(384, 492, 1, false),
                s(800, 600, 2, true)); // 世界边界（解析允许，游戏内玩家实际不会到这里）
        GhostTrace parsed = GhostStore.parse(GhostStore.format(original));
        assertEquals(original.frames(), parsed.frames());
        assertEquals(original, parsed, "位打包往返后逐帧完全一致");
    }

    @Test
    void formatRejectsEmptyTrace() {
        assertThrows(InvalidSaveFileException.class, () -> GhostStore.format(GhostTrace.empty()));
        assertThrows(InvalidSaveFileException.class, () -> GhostStore.format(null));
    }

    @Test
    void parseRejectsWrongMagicAndWrongKind() {
        String good = "DEEPREEF 1\nGHOST 1\nframes=1\n" + payload(1, 2, 0, false) + "\n";
        assertThrows(InvalidSaveFileException.class,
                () -> GhostStore.parse(good.replace("DEEPREEF 1", "DEEPREEF 9")));
        assertThrows(InvalidSaveFileException.class,
                () -> GhostStore.parse(good.replace("GHOST 1", "GHOST 2")));
        assertThrows(InvalidSaveFileException.class, () -> GhostStore.parse(""));
        assertThrows(InvalidSaveFileException.class, () -> GhostStore.parse(null));
    }

    @Test
    void parseRejectsBadLineCountAndBadFrameCount() {
        String payload = payload(1, 2, 0, false);
        assertThrows(InvalidSaveFileException.class,
                () -> GhostStore.parse("DEEPREEF 1\nGHOST 1\nframes=1\n"));
        assertThrows(InvalidSaveFileException.class,
                () -> GhostStore.parse("DEEPREEF 1\nGHOST 1\ncount=1\n" + payload + "\n"));
        assertThrows(InvalidSaveFileException.class,
                () -> GhostStore.parse("DEEPREEF 1\nGHOST 1\nframes=abc\n" + payload + "\n"));
        assertThrows(InvalidSaveFileException.class,
                () -> GhostStore.parse("DEEPREEF 1\nGHOST 1\nframes=0\n" + payload + "\n"));
    }

    @Test
    void parseRejectsBrokenPayloadAndLengthMismatch() {
        assertThrows(InvalidSaveFileException.class,
                () -> GhostStore.parse("DEEPREEF 1\nGHOST 1\nframes=1\n!!!not-base64!!!\n"));
        // 帧数写 2 但只有 1 帧载荷
        assertThrows(InvalidSaveFileException.class,
                () -> GhostStore.parse("DEEPREEF 1\nGHOST 1\nframes=2\n" + payload(1, 2, 0, false) + "\n"));
    }

    @Test
    void parseRejectsSampleOutOfWorldBounds() {
        String bad = "DEEPREEF 1\nGHOST 1\nframes=1\n" + payload(900, 10, 0, false) + "\n";
        assertThrows(InvalidSaveFileException.class, () -> GhostStore.parse(bad));
        String badY = "DEEPREEF 1\nGHOST 1\nframes=1\n" + payload(10, 700, 0, false) + "\n";
        assertThrows(InvalidSaveFileException.class, () -> GhostStore.parse(badY));
    }

    // ===================== 文件读写 =====================

    @Test
    void saveThenLoadRoundTripsThroughDisk() throws Exception {
        GhostStore store = new GhostStore(tempDir.resolve("ghost-timed.txt"));
        GhostTrace original = traceOf(s(100, 492, 0, false), s(104, 488, 2, true));
        store.saveQuietly(original);
        assertTrue(Files.exists(store.file()));
        assertEquals(original, store.load());
    }

    @Test
    void loadReturnsEmptyWhenFileMissing() throws Exception {
        GhostStore store = new GhostStore(tempDir.resolve("nope.txt"));
        assertTrue(store.load().isEmpty());
        assertTrue(store.loadOrEmpty().isEmpty());
    }

    @Test
    void saveQuietlySkipsEmptyTrace() {
        GhostStore store = new GhostStore(tempDir.resolve("ghost-empty.txt"));
        store.saveQuietly(GhostTrace.empty());
        store.saveQuietly(null);
        assertFalse(Files.exists(store.file()), "空轨迹不产生空文件");
    }

    @Test
    void corruptFileIsQuarantinedAndTreatedAsNoGhost() throws Exception {
        GhostStore store = new GhostStore(tempDir.resolve("ghost-endless.txt"));
        Files.writeString(store.file(), "DEEPREEF 1\nGHOST 1\nframes=5\nbroken\n", StandardCharsets.UTF_8);
        List<String> notices = new ArrayList<>();
        store.setNotifier(notices::add);

        GhostTrace loaded = store.loadOrEmpty();
        assertTrue(loaded.isEmpty(), "坏档当作没有幽灵");
        assertFalse(Files.exists(store.file()), "坏档被移走，下次启动不再读到");
        assertTrue(Files.exists(store.corruptFile()), "坏档改名隔离为 .corrupt");
        assertEquals(1, notices.size(), "通过注入的回调告知玩家");
    }

    // ===================== 归档 =====================

    @Test
    void vaultKeepsEachKeyInItsOwnFileAndIsolatesCorruption() throws Exception {
        GhostVault vault = new GhostVault(tempDir);
        GhostTrace timed = traceOf(s(10, 492, 0, false));
        GhostTrace level3 = traceOf(s(20, 492, 1, true));
        vault.save("timed", timed);
        vault.save("level-3", level3);

        assertEquals(tempDir.resolve("ghost-timed.txt"), vault.fileOf("timed"));
        assertEquals(tempDir.resolve("ghost-level-3.txt"), vault.fileOf("level-3"));
        assertEquals(timed, vault.load("timed"));
        assertEquals(level3, vault.load("level-3"));

        // 把其中一个文件写坏：只影响这一个键
        Files.writeString(vault.fileOf("timed"), "garbage", StandardCharsets.UTF_8);
        assertTrue(vault.load("timed").isEmpty());
        assertEquals(level3, vault.load("level-3"), "其它模式的幽灵不受影响");
    }

    @Test
    void vaultRejectsUnsafeKeys() {
        GhostVault vault = new GhostVault(tempDir);
        assertThrows(IllegalArgumentException.class, () -> vault.fileOf("../evil"));
        assertThrows(IllegalArgumentException.class, () -> vault.fileOf("Timed"));
        assertThrows(IllegalArgumentException.class, () -> vault.fileOf(""));
        assertThrows(IllegalArgumentException.class, () -> vault.fileOf(null));
    }

    @Test
    void vaultSaveSkipsEmptyTraceAndLoadReturnsEmptyForUnknownKey() {
        GhostVault vault = new GhostVault(tempDir);
        vault.save("survival", GhostTrace.empty());
        assertFalse(Files.exists(vault.fileOf("survival")));
        assertTrue(vault.load("survival").isEmpty());
    }
}
