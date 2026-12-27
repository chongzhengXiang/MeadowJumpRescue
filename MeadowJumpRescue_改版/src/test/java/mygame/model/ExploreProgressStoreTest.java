package mygame.model;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.BitSet;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/**
 * 探索闯关进度与存档测试：内存记录只增不减、存档格式往返、坏档隔离。
 */
class ExploreProgressStoreTest {

    @Test
    void progressKeepsBestValues() {
        ExploreProgress p = new ExploreProgress();
        assertFalse(p.isCleared(1));
        assertEquals(0, p.bestTimeOf(1));
        assertEquals(0, p.bestCoinsOf(1));
        assertTrue(p.isUnlocked(1));

        assertTrue(p.recordClear(1, 41.3, 8));
        assertTrue(p.isCleared(1));
        assertEquals(41.3, p.bestTimeOf(1));
        assertEquals(8, p.bestCoinsOf(1));
        assertEquals(1, p.clearedCount());

        // 更慢且金币更少：不覆盖最佳
        assertFalse(p.recordClear(1, 55.0, 5));
        assertEquals(41.3, p.bestTimeOf(1));
        assertEquals(8, p.bestCoinsOf(1));

        // 更快但金币更多：两项都刷新
        assertTrue(p.recordClear(1, 38.2, 10));
        assertEquals(38.2, p.bestTimeOf(1));
        assertEquals(10, p.bestCoinsOf(1));

        p.reset();
        assertFalse(p.isCleared(1));
        assertEquals(0, p.clearedCount());
    }

    @Test
    void formatAndParseRoundTrip() throws Exception {
        ExploreProgress p = new ExploreProgress();
        p.recordClear(1, 41.3, 9);
        String text = ExploreProgressStore.format(p);
        assertTrue(text.startsWith(ExploreProgressStore.MAGIC + "\n"));
        ExploreProgress back = ExploreProgressStore.parse(text);
        assertTrue(back.isCleared(1));
        assertEquals(41.3, back.bestTimeOf(1));
        assertEquals(9, back.bestCoinsOf(1));
    }

    @Test
    void emptyProgressFormatsHeaderOnlyAndParsesBack() throws Exception {
        ExploreProgress empty = new ExploreProgress();
        String text = ExploreProgressStore.format(empty);
        ExploreProgress back = ExploreProgressStore.parse(text);
        assertFalse(back.isCleared(1));
        assertEquals(0, back.clearedCount());
    }

    @Test
    void malformedSavesAreRejected() {
        assertThrows(InvalidSaveFileException.class, () -> ExploreProgressStore.parse(null));
        assertThrows(InvalidSaveFileException.class, () -> ExploreProgressStore.parse(""));
        assertThrows(InvalidSaveFileException.class, () -> ExploreProgressStore.parse("BADMAGIC 1\n"));
        assertThrows(InvalidSaveFileException.class,
                () -> ExploreProgressStore.parse("DEEPREEF 1\nlevel 2 cleared 1 time 10.0 coins 1\n"));
        assertThrows(InvalidSaveFileException.class,
                () -> ExploreProgressStore.parse("DEEPREEF 1\nlevel 1 cleared 1 time -3 coins 1\n"));
        assertThrows(InvalidSaveFileException.class,
                () -> ExploreProgressStore.parse("DEEPREEF 1\nlevel 1 cleared 2 time 10.0 coins 1\n"));
        assertThrows(InvalidSaveFileException.class,
                () -> ExploreProgressStore.parse("DEEPREEF 1\nlevel 1 cleared 1 time 10.0 coins -1\n"));
        assertThrows(InvalidSaveFileException.class,
                () -> ExploreProgressStore.parse("DEEPREEF 1\nlevel 1 cleared 1 time abc coins 1\n"));
        assertThrows(InvalidSaveFileException.class,
                () -> ExploreProgressStore.parse("DEEPREEF 1\n"
                        + "level 1 cleared 1 time 10.0 coins 1\n"
                        + "level 1 cleared 1 time 12.0 coins 2\n"));
        assertThrows(InvalidSaveFileException.class,
                () -> ExploreProgressStore.parse("DEEPREEF 1\nlevel 1 cleared 1 time 10.0\n"));
    }

    @Test
    void saveAndLoadRoundTripInTempDir(@TempDir Path dir) {
        Path file = dir.resolve("explore-progress.txt");
        ExploreProgressStore store = new ExploreProgressStore(file);
        ExploreProgress p = new ExploreProgress();
        assertTrue(store.save(p.recordClear(1, 39.9, 10) ? p : p));
        ExploreProgress loaded = store.loadOrFresh();
        assertTrue(loaded.isCleared(1));
        assertEquals(39.9, loaded.bestTimeOf(1));
        assertEquals(10, loaded.bestCoinsOf(1));
        assertTrue(store.save(null) == false);
    }

    @Test
    void corruptFileIsQuarantinedAndFreshProgressReturned(@TempDir Path dir) throws Exception {
        Path file = dir.resolve("explore-progress.txt");
        Files.writeString(file, "GARBAGE\n", StandardCharsets.UTF_8);
        ExploreProgressStore store = new ExploreProgressStore(file);
        StringBuilder msg = new StringBuilder();
        store.setNotifier(msg::append);
        ExploreProgress p = store.loadOrFresh();
        assertFalse(p.isCleared(1));
        assertFalse(Files.exists(file), "坏档应被移走隔离");
        assertTrue(Files.exists(store.corruptFile()), "坏档应留为 .corrupt");
        assertTrue(msg.length() > 0, "坏档应提示玩家");
    }

    // ===================== 迷雾位图（B 阶段） =====================

    @Test
    void fogMergeIsUnionOnlyAndIgnoresOutOfRangeBits() {
        ExploreProgress p = new ExploreProgress();
        assertEquals(0, p.exploredCount(1));
        assertEquals(0, p.explorationPercent(1));
        assertFalse(p.mergeExplored(1, null));
        assertFalse(p.mergeExplored(1, new BitSet()));

        BitSet a = new BitSet();
        a.set(0, 20); // 前两行共 20 格
        assertTrue(p.mergeExplored(1, a));
        assertEquals(20, p.exploredCount(1));
        assertEquals(50, p.explorationPercent(1));
        assertFalse(p.mergeExplored(1, a), "重复并入同一区域不算变化");

        // 已探索的位只增不减：并入更小的集合也不清掉旧位
        BitSet small = new BitSet();
        small.set(0);
        assertFalse(p.mergeExplored(1, small));
        assertEquals(20, p.exploredCount(1));

        // 超出 40 格的位被丢弃：对结果无影响
        BitSet outOfRange = new BitSet();
        outOfRange.set(39);
        outOfRange.set(100);
        assertTrue(p.mergeExplored(1, outOfRange));
        assertEquals(21, p.exploredCount(1));
        assertEquals(52, p.explorationPercent(1));
        assertFalse(p.exploredOf(1).get(100), "越界位不应进入进度");
        // 取出的副本改动不影响进度
        BitSet copy = p.exploredOf(1);
        copy.clear();
        assertEquals(21, p.exploredCount(1));

        p.reset();
        assertEquals(0, p.exploredCount(1));
    }

    @Test
    void formatWritesFogLineAndParseRestoresIt() throws Exception {
        ExploreProgress p = new ExploreProgress();
        p.recordClear(1, 41.3, 9);
        BitSet bits = new BitSet();
        for (int r = 0; r < 4; r++) {
            for (int c = 0; c < 5; c++) {
                bits.set(r * 10 + c); // 前 5 列（4 行 × 5 列 = 20 格）
            }
        }
        bits.set(39); // 第 4 行第 10 列
        p.mergeExplored(1, bits);

        String text = ExploreProgressStore.format(p);
        assertTrue(text.startsWith(ExploreProgressStore.MAGIC + "\n"));
        assertTrue(text.contains("level 1 cleared 1 time 41.3 coins 9\n"));
        String bitsText = ExploreFog.toBitString(p.exploredOf(1), 1600);
        assertTrue(text.contains("fog 1 cols 10 rows 4 bits " + bitsText + "\n"),
                "应写出完整位串，实际为:\n" + text);

        ExploreProgress back = ExploreProgressStore.parse(text);
        assertTrue(back.isCleared(1));
        assertEquals(41.3, back.bestTimeOf(1));
        assertEquals(9, back.bestCoinsOf(1));
        assertEquals(21, back.exploredCount(1));
        assertEquals(52, back.explorationPercent(1));
        // 逐格核对：前 5 列全亮，第 10 列仅第 4 行（第 40 格）亮
        for (int r = 0; r < 4; r++) {
            for (int c = 0; c < 10; c++) {
                boolean expect = c < 5 || (c == 9 && r == 3);
                assertEquals(expect, ExploreFog.isExplored(back.exploredOf(1), c, r, 10),
                        "格 (" + c + "," + r + ") 恢复状态不符");
            }
        }
    }

    @Test
    void fogWithoutClearRecordRoundTripsAndCleanProgressWritesNoFogLine() throws Exception {
        ExploreProgress p = new ExploreProgress();
        BitSet bits = new BitSet();
        bits.set(0, 20);
        p.mergeExplored(1, bits);
        String text = ExploreProgressStore.format(p);
        assertFalse(text.contains("level 1"), "未通关不写 level 行");
        assertTrue(text.contains("fog 1 cols 10 rows 4 bits "));
        ExploreProgress back = ExploreProgressStore.parse(text);
        assertFalse(back.isCleared(1));
        assertEquals(20, back.exploredCount(1));

        // 空进度不写 fog 行，旧格式存档仍可读
        String empty = ExploreProgressStore.format(new ExploreProgress());
        assertFalse(empty.contains("fog"));
        assertFalse(ExploreProgressStore.parse(empty).isCleared(1));
        // 旧版只有 level 行的存档也能读（迷雾从空开始）
        ExploreProgress legacy = ExploreProgressStore.parse(
                "DEEPREEF 1\nlevel 1 cleared 1 time 50.0 coins 4\n");
        assertTrue(legacy.isCleared(1));
        assertEquals(0, legacy.exploredCount(1));
    }

    @Test
    void malformedFogRecordsAreRejected() {
        String zero40 = "0".repeat(40);
        assertThrows(InvalidSaveFileException.class,
                () -> ExploreProgressStore.parse("DEEPREEF 1\nfog 1 cols 10 bits " + zero40 + "\n"));
        assertThrows(InvalidSaveFileException.class,
                () -> ExploreProgressStore.parse("DEEPREEF 1\nfog 1 cols 10 rows 4 bits\n"));
        assertThrows(InvalidSaveFileException.class,
                () -> ExploreProgressStore.parse("DEEPREEF 1\nfog 2 cols 10 rows 4 bits " + zero40 + "\n"));
        assertThrows(InvalidSaveFileException.class,
                () -> ExploreProgressStore.parse("DEEPREEF 1\nfog x cols 10 rows 4 bits " + zero40 + "\n"));
        assertThrows(InvalidSaveFileException.class,
                () -> ExploreProgressStore.parse("DEEPREEF 1\nfog 1 col 10 rows 4 bits " + zero40 + "\n"));
        assertThrows(InvalidSaveFileException.class,
                () -> ExploreProgressStore.parse("DEEPREEF 1\nfog 1 cols 0 rows 4 bits \n"));
        assertThrows(InvalidSaveFileException.class,
                () -> ExploreProgressStore.parse("DEEPREEF 1\nfog 1 cols 10 rows 0 bits " + zero40 + "\n"));
        assertThrows(InvalidSaveFileException.class,
                () -> ExploreProgressStore.parse("DEEPREEF 1\nfog 1 cols 10 rows 4 bits " + "0".repeat(39) + "\n"));
        assertThrows(InvalidSaveFileException.class,
                () -> ExploreProgressStore.parse("DEEPREEF 1\nfog 1 cols 10 rows 4 bits " + "2".repeat(40) + "\n"));
        assertThrows(InvalidSaveFileException.class,
                () -> ExploreProgressStore.parse("DEEPREEF 1\n"
                        + "fog 1 cols 10 rows 4 bits " + zero40 + "\n"
                        + "fog 1 cols 10 rows 4 bits " + zero40 + "\n"));
        assertThrows(InvalidSaveFileException.class,
                () -> ExploreProgressStore.parse("DEEPREEF 1\nbogus 1 cols 10 rows 4 bits " + zero40 + "\n"));
    }

    @Test
    void fogWithStaleGridSizeIsIgnoredButOtherRecordsSurvive() throws Exception {
        // 旧存档里的迷雾格网与当前关卡（10 列 × 4 行）不一致：忽略该行，不判坏档，通关记录保留
        String text = "DEEPREEF 1\n"
                + "level 1 cleared 1 time 42.0 coins 6\n"
                + "fog 1 cols 8 rows 4 bits " + "1".repeat(32) + "\n";
        ExploreProgress p = ExploreProgressStore.parse(text);
        assertTrue(p.isCleared(1));
        assertEquals(42.0, p.bestTimeOf(1));
        assertEquals(0, p.exploredCount(1), "过期格网的迷雾记录应被忽略");
    }

    @Test
    void saveAndLoadFogRoundTripInTempDir(@TempDir Path dir) {
        Path file = dir.resolve("explore-progress.txt");
        ExploreProgressStore store = new ExploreProgressStore(file);
        ExploreProgress p = new ExploreProgress();
        BitSet bits = new BitSet();
        bits.set(0, 25);
        p.mergeExplored(1, bits);
        assertTrue(store.save(p));
        ExploreProgress loaded = store.loadOrFresh();
        assertFalse(loaded.isCleared(1));
        assertEquals(25, loaded.exploredCount(1));
        assertEquals(62, loaded.explorationPercent(1));
    }
}
