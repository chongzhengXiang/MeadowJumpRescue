package mygame.model;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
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

/** 三星判定、解锁、最优记录覆盖、存档读写与坏档隔离、Campaign 流程。 */
class LevelProgressTest {

    @TempDir
    Path tempDir;

    // ===================== 三星判定（表 3） =====================

    @Test
    void stage1ThreeStarsNeedsTimeAndCoins() {
        StageSpec s1 = LevelCatalog.stage(1); // 6 枚目标、45s、coinStarMin 8
        // 剩余 18s = 40%，金币 8 = 门槛 → 三星
        assertEquals(3, LevelProgress.computeStars(s1, 8, 18_000.0));
        // 金币不够 → 2 星
        assertEquals(2, LevelProgress.computeStars(s1, 7, 18_000.0));
        // 时间不够 → 2 星
        assertEquals(2, LevelProgress.computeStars(s1, 8, 17_900.0));
        // 两项都不够 → 1 星
        assertEquals(1, LevelProgress.computeStars(s1, 7, 0.0));
        // 刚好达标过关（金币≥门槛但无剩余时间）→ 2 星
        assertEquals(2, LevelProgress.computeStars(s1, 8, 0.0));
        // 剩余时间远超 40% 但金币不足 → 2 星
        assertEquals(2, LevelProgress.computeStars(s1, 0, 45_000.0));
    }

    @Test
    void stage3StompGoalUsesIndependentCoinStarMin() {
        StageSpec s3 = LevelCatalog.stage(3); // 踩 4 只、50s、coinStarMin 6
        assertEquals(3, LevelProgress.computeStars(s3, 6, 20_000.0));
        assertEquals(2, LevelProgress.computeStars(s3, 5, 20_000.0));
        assertEquals(1, LevelProgress.computeStars(s3, 5, 19_000.0));
    }

    @Test
    void coinStarIsAchievableOnEveryStage() {
        for (StageSpec s : LevelCatalog.stages()) {
            // 全收金币 + 满时间星 → 三星
            int stars = LevelProgress.computeStars(s, s.coinTotal(), s.timeLimitSeconds() * 1000.0);
            assertEquals(3, stars, "stage " + s.number() + " 金币星必须可达");
        }
    }

    // ===================== 进度与最优记录 =====================

    @Test
    void freshProgressOnlyUnlocksStageOne() {
        LevelProgress p = new LevelProgress();
        assertEquals(1, p.unlocked());
        assertTrue(p.isUnlocked(1));
        for (int n = 2; n <= 5; n++) {
            assertFalse(p.isUnlocked(n));
        }
        assertFalse(p.allCleared());
        assertEquals(0, p.totalStars());
        assertEquals(0, p.totalCoins());
        assertEquals(0.0, p.totalTimeSeconds(), 1e-9);
    }

    @Test
    void recordClearUnlocksNextAndUpdatesBestIndependently() {
        LevelProgress p = new LevelProgress();
        p.recordClear(1, 3, 9, 31.5);
        assertEquals(2, p.unlocked());
        assertTrue(p.isUnlocked(2));
        assertFalse(p.isUnlocked(3));
        assertEquals(3, p.starsOf(1));
        assertEquals(9, p.bestCoinsOf(1));
        assertEquals(31.5, p.bestTimeOf(1), 1e-9);

        // 重打：星更少、金币更多、用时更短 → 各自独立刷新
        p.recordClear(1, 1, 10, 30.0);
        assertEquals(3, p.starsOf(1), "最高星不被更差成绩覆盖");
        assertEquals(10, p.bestCoinsOf(1), "更多金币覆盖");
        assertEquals(30.0, p.bestTimeOf(1), 1e-9, "更快用时覆盖");
        assertEquals(2, p.unlocked(), "重打不改变解锁进度");

        // 更差成绩不改任何一项
        p.recordClear(1, 2, 8, 40.0);
        assertEquals(3, p.starsOf(1));
        assertEquals(10, p.bestCoinsOf(1));
        assertEquals(30.0, p.bestTimeOf(1), 1e-9);

        // 相等成绩不算更优
        p.recordClear(1, 3, 10, 30.0);
        assertEquals(3, p.starsOf(1));
        assertEquals(10, p.bestCoinsOf(1));
        assertEquals(30.0, p.bestTimeOf(1), 1e-9);
    }

    @Test
    void unlockCapsAtFiveAndAllClearedForSummary() {
        LevelProgress p = new LevelProgress();
        for (int n = 1; n <= 5; n++) {
            p.recordClear(n, 2, 10 + n, 20.0 + n);
        }
        assertEquals(5, p.unlocked());
        assertTrue(p.allCleared());
        assertEquals(10, p.totalStars());
        assertEquals(11 + 12 + 13 + 14 + 15, p.totalCoins());
        assertEquals(21 + 22 + 23 + 24 + 25, p.totalTimeSeconds(), 1e-9);
        assertTrue(p.isCleared(5));
        assertFalse(p.isPerfect(1));
        p.recordClear(1, 3, 8, 18.0);
        assertTrue(p.isPerfect(1));
        assertEquals(11, p.totalStars());
        assertEquals(5, p.unlocked());
    }

    // ===================== 存档格式 =====================

    @Test
    void formatAndParseRoundTrip() throws Exception {
        LevelProgress p = new LevelProgress();
        p.recordClear(1, 3, 42, 31.5);
        p.recordClear(2, 2, 55, 38.0);
        String text = LevelProgressStore.format(p);
        assertTrue(text.startsWith("DEEPREEF 2\n"));
        assertTrue(text.contains("unlocked 3\n"));
        assertTrue(text.contains("1 3 42 31.5\n"));
        assertTrue(text.contains("2 2 55 38.0\n"));

        LevelProgress parsed = LevelProgressStore.parse(text);
        assertEquals(3, parsed.unlocked());
        assertEquals(3, parsed.starsOf(1));
        assertEquals(42, parsed.bestCoinsOf(1));
        assertEquals(31.5, parsed.bestTimeOf(1), 1e-9);
        assertEquals(2, parsed.starsOf(2));
        assertEquals(55, parsed.bestCoinsOf(2));
        assertEquals(38.0, parsed.bestTimeOf(2), 1e-9);
        assertEquals(0, parsed.starsOf(3));
    }

    @Test
    void parseAcceptsSpecSample() throws Exception {
        LevelProgress p = LevelProgressStore.parse("DEEPREEF 2\nunlocked 3\n1 3 42 31.5\n2 2 55 38.0\n");
        assertEquals(3, p.unlocked());
        assertEquals(2, p.starsOf(2));
    }

    @Test
    void parseRejectsInvalidContent() {
        assertThrows(InvalidSaveFileException.class, () -> LevelProgressStore.parse(null));
        assertThrows(InvalidSaveFileException.class, () -> LevelProgressStore.parse(""));
        assertThrows(InvalidSaveFileException.class, () -> LevelProgressStore.parse("DEEPREEF 1\nunlocked 1\n"));
        assertThrows(InvalidSaveFileException.class, () -> LevelProgressStore.parse("DEEPREEF 2\nunlocked 0\n"));
        assertThrows(InvalidSaveFileException.class, () -> LevelProgressStore.parse("DEEPREEF 2\nunlocked 6\n"));
        assertThrows(InvalidSaveFileException.class, () -> LevelProgressStore.parse("DEEPREEF 2\nunlocked abc\n"));
        assertThrows(InvalidSaveFileException.class, () -> LevelProgressStore.parse("DEEPREEF 2\nunlocked 1\n6 3 10 20.0\n"));
        assertThrows(InvalidSaveFileException.class, () -> LevelProgressStore.parse("DEEPREEF 2\nunlocked 1\n0 1 10 20.0\n"));
        assertThrows(InvalidSaveFileException.class, () -> LevelProgressStore.parse("DEEPREEF 2\nunlocked 1\n1 4 10 20.0\n"));
        assertThrows(InvalidSaveFileException.class, () -> LevelProgressStore.parse("DEEPREEF 2\nunlocked 1\n1 2 -1 20.0\n"));
        assertThrows(InvalidSaveFileException.class, () -> LevelProgressStore.parse("DEEPREEF 2\nunlocked 1\n1 2 10 -0.1\n"));
        assertThrows(InvalidSaveFileException.class, () -> LevelProgressStore.parse("DEEPREEF 2\nunlocked 1\n1 2 10\n"));
        assertThrows(InvalidSaveFileException.class, () -> LevelProgressStore.parse(
                "DEEPREEF 2\nunlocked 2\n1 2 10 20.0\n1 1 5 30.0\n"));
        assertThrows(InvalidSaveFileException.class, () -> LevelProgressStore.parse("DEEPREEF 2\nunlocked 1\n1 2 x 20.0\n"));
    }

    @Test
    void saveThenLoadRoundTripAndNoTempLeft() throws Exception {
        Path file = tempDir.resolve("progress-levels.txt");
        LevelProgressStore store = new LevelProgressStore(file);
        LevelProgress p = new LevelProgress();
        p.recordClear(1, 3, 12, 18.4);
        assertTrue(store.save(p));
        assertTrue(Files.exists(file));
        assertFalse(Files.exists(tempDir.resolve("progress-levels.txt.tmp")));

        LevelProgress loaded = store.load();
        assertEquals(2, loaded.unlocked());
        assertEquals(3, loaded.starsOf(1));
        assertEquals(12, loaded.bestCoinsOf(1));
        assertEquals(18.4, loaded.bestTimeOf(1), 1e-9);
    }

    @Test
    void missingFileLoadsFreshDefault() {
        LevelProgressStore store = new LevelProgressStore(tempDir.resolve("absent.txt"));
        LevelProgress p = store.loadOrFresh();
        assertEquals(1, p.unlocked());
        assertEquals(0, p.totalStars());
    }

    @Test
    void corruptFileIsQuarantinedAndNotifies() throws IOException {
        Path file = tempDir.resolve("progress-levels.txt");
        Files.writeString(file, "garbage content", StandardCharsets.UTF_8);
        LevelProgressStore store = new LevelProgressStore(file);
        List<String> notices = new ArrayList<>();
        store.setNotifier(notices::add);

        LevelProgress p = store.loadOrFresh();
        assertEquals(1, p.unlocked());
        assertFalse(Files.exists(file));
        assertTrue(Files.exists(tempDir.resolve("progress-levels.txt.corrupt")));
        assertEquals(1, notices.size());
        assertTrue(notices.get(0).toLowerCase().contains("could not be read"));
    }

    @Test
    void outOfRangeFileIsAlsoQuarantined() throws IOException {
        Path file = tempDir.resolve("progress-levels.txt");
        Files.writeString(file, "DEEPREEF 2\nunlocked 3\n1 9 10 20.0\n", StandardCharsets.UTF_8);
        LevelProgressStore store = new LevelProgressStore(file);
        LevelProgress p = store.loadOrFresh();
        assertEquals(1, p.unlocked());
        assertTrue(Files.exists(tempDir.resolve("progress-levels.txt.corrupt")));
    }

    // ===================== Campaign =====================

    @Test
    void campaignStartsOnlyUnlockedStageAndUnlocksAfterClear() {
        LevelProgressStore store = new LevelProgressStore(tempDir.resolve("progress-levels.txt"));
        Campaign campaign = new Campaign(store);
        assertFalse(campaign.isFinished());
        assertEquals(1, campaign.start(1).number());
        assertEquals(1, campaign.currentStage());
        assertThrows(IllegalArgumentException.class, () -> campaign.start(2));

        assertTrue(campaign.onCleared(2, 9, 30.0));
        assertEquals(2, campaign.progress().unlocked());
        assertEquals(2, campaign.progress().starsOf(1));
        assertEquals(2, campaign.start(2).number());
        assertEquals(2, campaign.currentStage());
        // retry 不改当前关与进度
        assertEquals(2, campaign.retry().number());
        assertEquals(2, campaign.progress().unlocked());
        assertEquals(3, campaign.nextStageNumber());
    }

    @Test
    void campaignPersistsAcrossInstances() {
        Path file = tempDir.resolve("progress-levels.txt");
        LevelProgressStore store1 = new LevelProgressStore(file);
        Campaign c1 = new Campaign(store1);
        c1.start(1);
        c1.onCleared(3, 11, 29.5);

        Campaign c2 = new Campaign(new LevelProgressStore(file));
        assertEquals(2, c2.progress().unlocked());
        assertEquals(3, c2.progress().starsOf(1));
        assertEquals(11, c2.progress().bestCoinsOf(1));
        assertEquals(29.5, c2.progress().bestTimeOf(1), 1e-9);
        for (int n = 1; n <= 5; n++) {
            c2.start(n);
            c2.onCleared(1, 5, 40.0);
        }
        assertTrue(c2.isFinished());
        assertEquals(0, c2.nextStageNumber());
    }

    @Test
    void corruptProgressDoesNotBlockCampaignStart() throws IOException {
        Path file = tempDir.resolve("progress-levels.txt");
        Files.writeString(file, "not a save", StandardCharsets.UTF_8);
        LevelProgressStore store = new LevelProgressStore(file);
        Campaign campaign = new Campaign(store);
        assertNotNull(campaign.progress());
        assertEquals(1, campaign.progress().unlocked());
        assertEquals(1, campaign.start(1).number());
    }
}
