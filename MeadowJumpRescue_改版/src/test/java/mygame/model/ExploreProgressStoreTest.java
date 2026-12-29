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
 * 探索闯关进度与存档测试：内存记录只增不减、星级评价规则、存档格式往返（含旧档兼容）、坏档隔离。
 */
class ExploreProgressStoreTest {

    @Test
    void progressKeepsBestValues() {
        ExploreProgress p = new ExploreProgress();
        assertFalse(p.isCleared(1));
        assertEquals(0, p.starsOf(1));
        assertEquals(0, p.totalStars());
        assertEquals(0, p.bestTimeOf(1));
        assertEquals(0, p.bestCoinsOf(1));
        assertEquals(0, p.bestPearlsOf(1));
        assertTrue(p.isUnlocked(1));

        assertTrue(p.recordClear(1, 2, 41.3, 8, 1));
        assertTrue(p.isCleared(1));
        assertEquals(2, p.starsOf(1));
        assertEquals(2, p.totalStars());
        assertEquals(41.3, p.bestTimeOf(1));
        assertEquals(8, p.bestCoinsOf(1));
        assertEquals(1, p.bestPearlsOf(1));
        assertEquals(1, p.clearedCount());

        // 更慢且金币更少、星数更低：不覆盖最佳
        assertFalse(p.recordClear(1, 1, 55.0, 5, 1));
        assertEquals(2, p.starsOf(1));
        assertEquals(41.3, p.bestTimeOf(1));
        assertEquals(8, p.bestCoinsOf(1));

        // 更快且金币更多：两项都刷新
        assertTrue(p.recordClear(1, 2, 38.2, 10, 1));
        assertEquals(38.2, p.bestTimeOf(1));
        assertEquals(10, p.bestCoinsOf(1));

        // 只刷新晶石：星数/用时/金币保持历史最佳
        assertTrue(p.recordClear(1, 2, 45.0, 3, 3));
        assertEquals(3, p.bestPearlsOf(1));
        assertEquals(38.2, p.bestTimeOf(1));
        assertEquals(10, p.bestCoinsOf(1));
        assertEquals(2, p.starsOf(1));

        // 星级提高但用时更慢：只刷新星级与金币上限
        assertTrue(p.recordClear(1, 3, 60.0, 11, 3));
        assertEquals(3, p.starsOf(1));
        assertEquals(3, p.totalStars());
        assertEquals(38.2, p.bestTimeOf(1));
        assertEquals(11, p.bestCoinsOf(1));

        // 完全相同的记录：无变化
        assertFalse(p.recordClear(1, 3, 60.0, 11, 3));

        p.reset();
        assertFalse(p.isCleared(1));
        assertEquals(0, p.starsOf(1));
        assertEquals(0, p.totalStars());
        assertEquals(0, p.bestPearlsOf(1));
        assertEquals(0, p.clearedCount());
    }

    @Test
    void computeStarsFollowsRules() {
        ExploreLevel lv = ExploreCatalog.level(1);
        assertEquals(3, ExploreCatalog.STARS_PER_LEVEL);
        assertEquals(ExploreCatalog.LEVEL_COUNT * ExploreCatalog.STARS_PER_LEVEL, ExploreCatalog.MAX_STARS);
        assertEquals(22.0, lv.parTimeSec());

        // 过关 1★ + 用时 ≤ par（含边界）+ 集齐 3 颗晶石
        assertEquals(1, ExploreProgress.computeStars(lv, 22.1, 0));
        assertEquals(2, ExploreProgress.computeStars(lv, 22.0, 0), "用时恰好等于 par 应给星");
        assertEquals(2, ExploreProgress.computeStars(lv, 30.0, 3), "超时但集齐晶石 = 过关 + 晶石");
        assertEquals(3, ExploreProgress.computeStars(lv, 22.0, 3), "全达成 3★");
        assertEquals(2, ExploreProgress.computeStars(lv, 16.9, 2), "少一颗晶石不得第 3 星");
        assertEquals(1, ExploreProgress.computeStars(lv, 0, 0), "没有有效用时只算过关");
        // 星数上限 3
        assertEquals(3, ExploreProgress.computeStars(lv, 5.0, 99));

        // 没有晶石的关卡不白送晶石星（最多 过关 + 用时 = 2★）
        ExploreLevel noPearls = new ExploreLevel(1, "无晶石关", 1600, 0, 60, 492,
                java.util.List.of(), java.util.List.of(), java.util.List.of(),
                java.util.List.of(), java.util.List.of(), 1520, 476, 22.0);
        assertEquals(2, ExploreProgress.computeStars(noPearls, 10.0, 0));
        assertEquals(1, ExploreProgress.computeStars(noPearls, 30.0, 0));
    }

    @Test
    void formatAndParseRoundTrip() throws Exception {
        ExploreProgress p = new ExploreProgress();
        p.recordClear(1, 2, 16.9, 10, 2);
        String text = ExploreProgressStore.format(p);
        assertTrue(text.startsWith(ExploreProgressStore.MAGIC + "\n"));
        assertTrue(text.contains("level 1 stars 2 time 16.9 coins 10 pearls 2\n"),
                "新格式 level 行应包含 stars 与 pearls，实际为:\n" + text);
        ExploreProgress back = ExploreProgressStore.parse(text);
        assertTrue(back.isCleared(1));
        assertEquals(2, back.starsOf(1));
        assertEquals(16.9, back.bestTimeOf(1));
        assertEquals(10, back.bestCoinsOf(1));
        assertEquals(2, back.bestPearlsOf(1));
    }

    @Test
    void legacyClearedRecordIsUpgradedWithDerivedStars() throws Exception {
        // 旧档：只有 cleared / time / coins，没有 stars / pearls —— 按用时推导 1~2★，晶石记 0
        ExploreProgress fast = ExploreProgressStore.parse(
                "DEEPREEF 1\nlevel 1 cleared 1 time 16.9 coins 10\n");
        assertTrue(fast.isCleared(1));
        assertEquals(2, fast.starsOf(1), "16.9 秒 ≤ par 22.0：过关 1★ + 用时 1★");
        assertEquals(16.9, fast.bestTimeOf(1));
        assertEquals(10, fast.bestCoinsOf(1));
        assertEquals(0, fast.bestPearlsOf(1), "旧档无晶石记录，记 0");

        // 保存后自动升级成新格式，再读回保持一致
        String upgraded = ExploreProgressStore.format(fast);
        assertTrue(upgraded.contains("level 1 stars 2 time 16.9 coins 10 pearls 0\n"), upgraded);
        ExploreProgress back = ExploreProgressStore.parse(upgraded);
        assertEquals(2, back.starsOf(1));
        assertEquals(0, back.bestPearlsOf(1));

        // 旧档超时：只有过关 1★
        ExploreProgress slow = ExploreProgressStore.parse(
                "DEEPREEF 1\nlevel 1 cleared 1 time 30.0 coins 4\n");
        assertEquals(1, slow.starsOf(1));

        // 旧档 cleared 0：合法但不计进度
        ExploreProgress notCleared = ExploreProgressStore.parse(
                "DEEPREEF 1\nlevel 1 cleared 0 time 10.0 coins 0\n");
        assertFalse(notCleared.isCleared(1));
        assertEquals(0, notCleared.starsOf(1));
        assertEquals(0, notCleared.clearedCount());
    }

    @Test
    void starsZeroRecordIsAcceptedButIgnored() throws Exception {
        ExploreProgress p = ExploreProgressStore.parse(
                "DEEPREEF 1\nlevel 1 stars 0 time 10.0 coins 1 pearls 0\n");
        assertFalse(p.isCleared(1));
        assertEquals(0, p.starsOf(1));
        assertEquals(0, p.bestCoinsOf(1));
    }

    @Test
    void malformedNewLevelRecordsAreRejected() {
        String badStarsHigh = "DEEPREEF 1\nlevel 1 stars 4 time 10.0 coins 1 pearls 0\n";
        String badStarsLow = "DEEPREEF 1\nlevel 1 stars -1 time 10.0 coins 1 pearls 0\n";
        String badPearls = "DEEPREEF 1\nlevel 1 stars 2 time 10.0 coins 1 pearls -1\n";
        String missingPearls = "DEEPREEF 1\nlevel 1 stars 2 time 10.0 coins 1\n";
        String badCoins = "DEEPREEF 1\nlevel 1 stars 2 time 10.0 coins -1 pearls 0\n";
        String badTime = "DEEPREEF 1\nlevel 1 stars 2 time abc coins 1 pearls 0\n";
        String badLevel = "DEEPREEF 1\nlevel 4 stars 2 time 10.0 coins 1 pearls 0\n";
        String duplicateNew = "DEEPREEF 1\n"
                + "level 1 stars 2 time 10.0 coins 1 pearls 0\n"
                + "level 1 stars 1 time 9.0 coins 1 pearls 0\n";
        String mixedNewAndLegacy = "DEEPREEF 1\n"
                + "level 1 stars 2 time 10.0 coins 1 pearls 0\n"
                + "level 1 cleared 1 time 12.0 coins 2\n";
        String swappedFields = "DEEPREEF 1\nlevel 1 stars 2 time 10.0 pearls 0 coins 1\n";
        for (String text : java.util.List.of(badStarsHigh, badStarsLow, badPearls, missingPearls,
                badCoins, badTime, badLevel, duplicateNew, mixedNewAndLegacy, swappedFields)) {
            assertThrows(InvalidSaveFileException.class, () -> ExploreProgressStore.parse(text),
                    "应判坏档: " + text);
        }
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
                () -> ExploreProgressStore.parse("DEEPREEF 1\nlevel 4 cleared 1 time 10.0 coins 1\n"));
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
    void levelTwoStarsAndRecordRoundTrip() throws Exception {
        ExploreLevel lv2 = ExploreCatalog.level(2);
        assertEquals(40.0, lv2.parTimeSec());
        assertEquals(3, ExploreProgress.computeStars(lv2, 40.0, 3), "≤ 40 秒 + 集齐晶石 = 3★");
        assertEquals(2, ExploreProgress.computeStars(lv2, 40.1, 3), "超时只能拿过关 + 晶石");
        assertEquals(2, ExploreProgress.computeStars(lv2, 39.9, 2));

        ExploreProgress p = new ExploreProgress();
        assertFalse(p.isUnlocked(2), "第 2 关需先通关第 1 关");
        assertTrue(p.recordClear(1, 3, 20.0, 10, 3));
        assertTrue(p.isUnlocked(2));
        assertTrue(p.recordClear(2, 2, 39.9, 15, 2));
        assertEquals(5, p.totalStars());
        String text = ExploreProgressStore.format(p);
        assertTrue(text.contains("level 2 stars 2 time 39.9 coins 15 pearls 2\n"), text);
        ExploreProgress back = ExploreProgressStore.parse(text);
        assertTrue(back.isCleared(2));
        assertEquals(2, back.starsOf(2));
        assertEquals(39.9, back.bestTimeOf(2));
        assertEquals(15, back.bestCoinsOf(2));
        assertEquals(2, back.bestPearlsOf(2));
        assertEquals(5, back.totalStars());
    }

    @Test
    void levelThreeStarsAndRecordRoundTrip() throws Exception {
        ExploreLevel lv3 = ExploreCatalog.level(3);
        assertEquals(52.0, lv3.parTimeSec());
        assertEquals(3, ExploreProgress.computeStars(lv3, 52.0, 3), "≤ 52 秒 + 集齐晶石 = 3★");
        assertEquals(2, ExploreProgress.computeStars(lv3, 52.1, 3), "超时只能拿过关 + 晶石");
        assertEquals(2, ExploreProgress.computeStars(lv3, 51.9, 2));

        ExploreProgress p = new ExploreProgress();
        assertFalse(p.isUnlocked(3), "第 3 关需先通关第 2 关");
        assertTrue(p.recordClear(1, 3, 20.0, 10, 3));
        assertFalse(p.isUnlocked(3), "只通关第 1 关还不能解锁第 3 关");
        assertTrue(p.recordClear(2, 2, 39.9, 15, 2));
        assertTrue(p.isUnlocked(3), "通关第 2 关后第 3 关解锁");
        assertTrue(p.recordClear(3, 3, 50.5, 20, 3));
        assertEquals(8, p.totalStars());
        assertEquals(3, p.clearedCount());
        String text = ExploreProgressStore.format(p);
        assertTrue(text.contains("level 3 stars 3 time 50.5 coins 20 pearls 3\n"), text);
        ExploreProgress back = ExploreProgressStore.parse(text);
        assertTrue(back.isCleared(3));
        assertEquals(3, back.starsOf(3));
        assertEquals(50.5, back.bestTimeOf(3));
        assertEquals(20, back.bestCoinsOf(3));
        assertEquals(3, back.bestPearlsOf(3));
        assertEquals(8, back.totalStars());
    }

    @Test
    void saveAndLoadRoundTripInTempDir(@TempDir Path dir) {
        Path file = dir.resolve("explore-progress.txt");
        ExploreProgressStore store = new ExploreProgressStore(file);
        ExploreProgress p = new ExploreProgress();
        assertTrue(store.save(p.recordClear(1, 1, 21.9, 10, 1) ? p : p));
        ExploreProgress loaded = store.loadOrFresh();
        assertTrue(loaded.isCleared(1));
        // 21.9 秒 ≤ 标准 22.0：星级按历史最佳推导会补上时间星（C4 前置：逐项 √ 与星星一致）
        assertEquals(2, loaded.starsOf(1));
        assertEquals(21.9, loaded.bestTimeOf(1));
        assertEquals(10, loaded.bestCoinsOf(1));
        assertEquals(1, loaded.bestPearlsOf(1));
        assertTrue(store.save(null) == false);

        // 旧格式文件走 loadOrFresh 也应被兼容读取（不判坏档）
        Path legacyFile = dir.resolve("legacy-explore-progress.txt");
        try {
            Files.writeString(legacyFile, "DEEPREEF 1\nlevel 1 cleared 1 time 18.0 coins 7\n",
                    StandardCharsets.UTF_8);
        } catch (Exception e) {
            throw new AssertionError(e);
        }
        ExploreProgress legacy = new ExploreProgressStore(legacyFile).loadOrFresh();
        assertTrue(legacy.isCleared(1));
        assertEquals(2, legacy.starsOf(1));
        assertEquals(7, legacy.bestCoinsOf(1));
        assertEquals(0, legacy.bestPearlsOf(1));
    }

    @Test
    void starsFollowBestTimeAndPearlsAcrossRuns() {
        ExploreProgress p = new ExploreProgress();
        // 第一次：超时但集齐晶石 → 过关 1★ + 晶石 1★ = 2★
        p.recordClear(1, 2, 25.0, 10, 3);
        assertEquals(2, p.starsOf(1));
        // 第二次：时间达标但本局只拿 1 颗晶石 → 合并历史最佳后三项都满足 → 3★
        p.recordClear(1, 1, 20.0, 4, 1);
        assertEquals(20.0, p.bestTimeOf(1));
        assertEquals(3, p.bestPearlsOf(1));
        assertEquals(3, p.starsOf(1));
        // 再打一局更差的成绩不会掉星
        p.recordClear(1, 1, 40.0, 1, 0);
        assertEquals(3, p.starsOf(1));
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
        p.recordClear(1, 1, 41.3, 9, 0);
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
        assertTrue(text.contains("level 1 stars 1 time 41.3 coins 9 pearls 0\n"));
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
                () -> ExploreProgressStore.parse("DEEPREEF 1\nfog 4 cols 10 rows 4 bits " + zero40 + "\n"));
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
