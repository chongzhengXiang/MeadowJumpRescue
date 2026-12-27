package mygame.model;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.HashSet;
import java.util.List;
import java.util.Set;
import org.junit.jupiter.api.Test;

/**
 * 双人闯关模型层：元素克制、关卡目录与校验、星级与进度记录（纯模型，不碰界面与线程）。
 */
class CoopModelTest {

    // ===================== 元素 =====================

    @Test
    void elementHurtsOnlyTheOppositeElement() {
        assertFalse(CoopElement.FIRE.hurtBy(CoopElement.FIRE));
        assertFalse(CoopElement.WATER.hurtBy(CoopElement.WATER));
        assertTrue(CoopElement.FIRE.hurtBy(CoopElement.WATER));
        assertTrue(CoopElement.WATER.hurtBy(CoopElement.FIRE));
        assertFalse(CoopElement.FIRE.hurtBy(null));
        assertFalse(CoopElement.WATER.hurtBy(null));
    }

    @Test
    void elementOfPlayerMapsIndexZeroToFireAndOneToWater() {
        assertEquals(CoopElement.FIRE, CoopElement.ofPlayer(0));
        assertEquals(CoopElement.WATER, CoopElement.ofPlayer(1));
        assertEquals(0, CoopElement.FIRE.playerIndex());
        assertEquals(1, CoopElement.WATER.playerIndex());
        assertThrows(IllegalArgumentException.class, () -> CoopElement.ofPlayer(2));
        assertThrows(IllegalArgumentException.class, () -> CoopElement.ofPlayer(-1));
    }

    @Test
    void elementDisplayTextIsNonBlank() {
        for (CoopElement el : CoopElement.values()) {
            assertFalse(el.charName().isBlank());
            assertFalse(el.elementName().isBlank());
            assertFalse(el.description().isBlank());
            assertTrue(el.label().contains(el.charName()));
        }
        assertEquals("炎", CoopElement.FIRE.charName());
        assertEquals("霜", CoopElement.WATER.charName());
    }

    // ===================== 关卡目录 =====================

    @Test
    void catalogHasTenLevelsWithDifferentLayoutsAndFullMechanismSet() {
        assertEquals(10, CoopCatalog.LEVEL_COUNT);
        assertEquals(10, CoopCatalog.levels().size());
        assertEquals(30, CoopCatalog.MAX_STARS);
        assertEquals(3, CoopCatalog.STARS_PER_LEVEL);

        Set<String> names = new HashSet<>();
        Set<String> scenes = new HashSet<>();
        for (int n = 1; n <= CoopCatalog.LEVEL_COUNT; n++) {
            CoopLevel lv = CoopCatalog.level(n);
            assertEquals(n, lv.number());
            assertTrue(names.add(lv.name()), "关卡名不应重复: " + lv.name());
            scenes.add(lv.sceneId());
            assertFalse(lv.hint().isBlank(), "第 " + n + " 关应有开局提示");
            assertTrue(lv.initialLives() >= 1);
            assertTrue(lv.parTimeSec() > 0);
            assertFalse(lv.platforms().isEmpty(), "第 " + n + " 关应有静态平台");
            assertEquals(2, lv.spawns().size());
            assertEquals(4, lv.crystals().size(), "每关 2 红 2 蓝晶石");
            assertEquals(2, lv.crystalTotal(CoopElement.FIRE));
            assertEquals(2, lv.crystalTotal(CoopElement.WATER));
            assertEquals(4, lv.crystalTotal());
            assertFalse(lv.pools().isEmpty());
            assertFalse(lv.plates().isEmpty());
            assertFalse(lv.bridges().isEmpty());
            assertEquals(2, lv.doors().size());
            assertEquals(CoopElement.FIRE, lv.doorOf(CoopElement.FIRE).element());
            assertEquals(CoopElement.WATER, lv.doorOf(CoopElement.WATER).element());
            for (CoopLevel.Plate plate : lv.plates()) {
                assertTrue(plate.bridgeIndex() >= 0 && plate.bridgeIndex() < lv.bridges().size());
            }
        }
        // 前 8 关各用一套不同场景主题（用尽全部 8 套）；第 9、10 关分别回到星夜幻境 / 熔岩终章
        assertEquals(8, scenes.size(), "前 8 关应覆盖全部 8 套场景主题");
        Set<String> firstEight = new HashSet<>();
        for (int n = 1; n <= 8; n++) {
            assertTrue(firstEight.add(CoopCatalog.level(n).sceneId()), "第 " + n + " 关场景应与前 8 关不同");
        }

        // 第 1 关保持原样板数据不变
        CoopLevel level = CoopCatalog.level(1);
        assertEquals("初遇熔岩", level.name());
        assertEquals("starlit", level.sceneId());
        assertEquals(3, level.initialLives());
        assertEquals(60.0, level.parTimeSec());
        assertEquals(new CoopLevel.Spawn(56, 492), level.spawnOf(CoopElement.FIRE));
        assertEquals(new CoopLevel.Spawn(96, 492), level.spawnOf(CoopElement.WATER));
        assertEquals(2, level.pools().size());
        assertEquals(CoopElement.FIRE, level.pools().get(0).element());
        assertEquals(CoopElement.WATER, level.pools().get(1).element());
        assertEquals(new CoopLevel.Charm(112, 426), level.charm());
        assertEquals(2, level.plates().size());
        assertEquals(0, level.plates().get(0).bridgeIndex());
        assertEquals(1, level.plates().get(1).bridgeIndex());
        assertEquals(2, level.bridges().size());

        // 第 2~5 关按顺序给出名称与场景
        assertEquals("镜湖石阶", CoopCatalog.level(2).name());
        assertEquals("meadow", CoopCatalog.level(2).sceneId());
        assertEquals("互换彼岸", CoopCatalog.level(3).name());
        assertEquals("thorn-dusk", CoopCatalog.level(3).sceneId());
        assertEquals("云梯回廊", CoopCatalog.level(4).name());
        assertEquals("snowfield", CoopCatalog.level(4).sceneId());
        assertEquals("熔心之巅", CoopCatalog.level(5).name());
        assertEquals("lava", CoopCatalog.level(5).sceneId());
        // 第 4 关：两块石板同时控制同一座桥（接力踩板）
        long bridge1Controllers = CoopCatalog.level(4).plates().stream().filter(p -> p.bridgeIndex() == 1).count();
        assertEquals(2, bridge1Controllers);

        // 第 6~8 关：用上剩余三套场景，都是 3 颗共享爱心
        assertEquals("三池回环", CoopCatalog.level(6).name());
        assertEquals("swamp", CoopCatalog.level(6).sceneId());
        assertEquals("彼岸交锁", CoopCatalog.level(7).name());
        assertEquals("lantern", CoopCatalog.level(7).sceneId());
        assertEquals("悬阶迷阵", CoopCatalog.level(8).name());
        assertEquals("mech-city", CoopCatalog.level(8).sceneId());
        for (int n = 6; n <= 8; n++) {
            assertEquals(3, CoopCatalog.level(n).initialLives(), "第 " + n + " 关共享爱心");
        }
        // 第 6 关三池三桥，第三座桥的板在上层高台
        assertEquals(3, CoopCatalog.level(6).pools().size());
        assertEquals(3, CoopCatalog.level(6).bridges().size());
        assertTrue(CoopCatalog.level(6).plates().stream().anyMatch(p -> p.y() < 540), "第 6 关应有高台石板");
        // 第 8 关两块并联石板分别接力桥 1 与桥 2
        long l8Relay1 = CoopCatalog.level(8).plates().stream().filter(p -> p.bridgeIndex() == 1).count();
        long l8Relay2 = CoopCatalog.level(8).plates().stream().filter(p -> p.bridgeIndex() == 2).count();
        assertEquals(2, l8Relay1, "第 8 关桥 1 应可接力");
        assertEquals(2, l8Relay2, "第 8 关桥 2 应可接力");

        // 第 9~10 关：高压关，共享爱心降为 2 颗，场景复用星夜幻境 / 熔岩终章
        assertEquals("星陨双城", CoopCatalog.level(9).name());
        assertEquals("starlit", CoopCatalog.level(9).sceneId());
        assertEquals(2, CoopCatalog.level(9).initialLives());
        assertEquals("熔渊终试", CoopCatalog.level(10).name());
        assertEquals("lava", CoopCatalog.level(10).sceneId());
        assertEquals(2, CoopCatalog.level(10).initialLives());
        assertEquals(4, CoopCatalog.level(10).plates().size(), "第 10 关四块石板");
        assertEquals(3, CoopCatalog.level(10).bridges().size(), "第 10 关三座桥");
    }

    @Test
    void catalogRejectsOutOfRangeLevelNumbers() {
        assertThrows(IllegalArgumentException.class, () -> CoopCatalog.level(0));
        assertThrows(IllegalArgumentException.class, () -> CoopCatalog.level(CoopCatalog.LEVEL_COUNT + 1));
    }

    // ===================== 关卡构造校验 =====================

    private static final List<CoopLevel.Spawn> SPAWNS =
            List.of(new CoopLevel.Spawn(10, 492), new CoopLevel.Spawn(40, 492));
    private static final List<CoopLevel.Door> DOORS = List.of(
            new CoopLevel.Door(CoopElement.FIRE, 600, 394, 40, 56),
            new CoopLevel.Door(CoopElement.WATER, 660, 394, 40, 56));
    private static final List<CoopLevel.Plate> PLATES = List.of(new CoopLevel.Plate(120, 540, 50, 0));
    private static final List<CoopLevel.Bridge> BRIDGES = List.of(new CoopLevel.Bridge(200, 456, 120, 10));

    private static CoopLevel level(int lives, double par, List<CoopLevel.Spawn> spawns,
                                   List<CoopLevel.Door> doors, List<CoopLevel.Plate> plates,
                                   List<CoopLevel.Bridge> bridges) {
        return new CoopLevel(1, "测试关", "meadow", "提示", lives, par,
                List.of(new GameConfig.Platform(0, 456, 100, 16)), spawns,
                List.of(new CoopLevel.Pool(CoopElement.FIRE, 200, 522, 60, 18)),
                List.of(new CoopLevel.Crystal(CoopElement.FIRE, 10, 400),
                        new CoopLevel.Crystal(CoopElement.WATER, 20, 400)),
                new CoopLevel.Charm(30, 420), plates, bridges, doors);
    }

    @Test
    void minimalValidLevelIsAccepted() {
        CoopLevel lv = level(2, 45.0, SPAWNS, DOORS, PLATES, BRIDGES);
        assertEquals(2, lv.initialLives());
        assertEquals(45.0, lv.parTimeSec());
        assertEquals(1, lv.crystalTotal(CoopElement.FIRE));
        assertEquals(1, lv.crystalTotal(CoopElement.WATER));
    }

    @Test
    void charmAndHintMayBeAbsent() {
        CoopLevel lv = new CoopLevel(1, "无护符关", "meadow", null, 1, 30.0, List.of(), SPAWNS,
                List.of(), List.of(), null, List.of(), List.of(), DOORS);
        assertEquals("", lv.hint());
        assertEquals(null, lv.charm());
        assertTrue(lv.crystals().isEmpty());
    }

    @Test
    void levelRejectsWrongSpawnCount() {
        assertThrows(IllegalArgumentException.class,
                () -> level(3, 60.0, List.of(SPAWNS.get(0)), DOORS, PLATES, BRIDGES));
        assertThrows(IllegalArgumentException.class,
                () -> level(3, 60.0, List.of(SPAWNS.get(0), SPAWNS.get(0), SPAWNS.get(1)), DOORS,
                        PLATES, BRIDGES));
    }

    @Test
    void levelNeedsExactlyOneFireDoorAndOneWaterDoor() {
        List<CoopLevel.Door> twoWater = List.of(
                new CoopLevel.Door(CoopElement.WATER, 600, 394, 40, 56),
                new CoopLevel.Door(CoopElement.WATER, 660, 394, 40, 56));
        assertThrows(IllegalArgumentException.class,
                () -> level(3, 60.0, SPAWNS, twoWater, PLATES, BRIDGES));
        assertThrows(IllegalArgumentException.class,
                () -> level(3, 60.0, SPAWNS, DOORS.subList(0, 1), PLATES, BRIDGES));
    }

    @Test
    void levelRejectsInvalidNumbersAndReferences() {
        assertThrows(IllegalArgumentException.class,
                () -> level(0, 60.0, SPAWNS, DOORS, PLATES, BRIDGES));
        assertThrows(IllegalArgumentException.class,
                () -> level(3, 0.0, SPAWNS, DOORS, PLATES, BRIDGES));
        assertThrows(IllegalArgumentException.class,
                () -> level(3, Double.NaN, SPAWNS, DOORS, PLATES, BRIDGES));
        List<CoopLevel.Plate> badPlate = List.of(new CoopLevel.Plate(120, 540, 50, 1));
        assertThrows(IllegalArgumentException.class,
                () -> level(3, 60.0, SPAWNS, DOORS, badPlate, BRIDGES));
        assertThrows(IllegalArgumentException.class,
                () -> level(3, 60.0, SPAWNS, DOORS, List.of(new CoopLevel.Plate(120, 540, 0, 0)), BRIDGES));
    }

    // ===================== 星级 =====================

    @Test
    void starsRewardTimeAndFullCrystalCollection() {
        CoopLevel lv = CoopCatalog.level(1); // par 60s，共 4 颗晶石
        assertEquals(1, CoopProgress.computeStars(lv, 61.0, 0));
        assertEquals(1, CoopProgress.computeStars(lv, 60.1, 3));
        assertEquals(2, CoopProgress.computeStars(lv, 61.0, 4));
        assertEquals(2, CoopProgress.computeStars(lv, 60.0, 2));
        assertEquals(3, CoopProgress.computeStars(lv, 60.0, 4));
        assertEquals(3, CoopProgress.computeStars(lv, 20.5, 4));
        assertThrows(IllegalArgumentException.class, () -> CoopProgress.computeStars(null, 10.0, 4));
    }

    @Test
    void starsOnTinyLevelWithoutCrystalsStillAwardCollectionStar() {
        CoopLevel lv = new CoopLevel(1, "无晶石关", "meadow", "", 1, 30.0, List.of(), SPAWNS,
                List.of(), List.of(), null, List.of(), List.of(), DOORS);
        assertEquals(3, CoopProgress.computeStars(lv, 12.0, 0));
        assertEquals(2, CoopProgress.computeStars(lv, 30.1, 0));
    }

    // ===================== 进度模型 =====================

    @Test
    void freshProgressIsEmpty() {
        CoopProgress p = new CoopProgress();
        assertEquals(0, p.totalStars());
        assertEquals(0, p.clearedCount());
        assertEquals(0, p.starsOf(1));
        assertEquals(0.0, p.bestTimeOf(1));
        assertEquals(0, p.bestCrystalsOf(1));
    }

    @Test
    void progressOutOfRangeLevelThrows() {
        CoopProgress p = new CoopProgress();
        assertThrows(IllegalArgumentException.class, () -> p.starsOf(0));
        assertThrows(IllegalArgumentException.class, () -> p.starsOf(CoopCatalog.LEVEL_COUNT + 1));
        assertThrows(IllegalArgumentException.class, () -> p.recordClear(CoopCatalog.LEVEL_COUNT + 1, 3, 10.0, 4));
        assertThrows(IllegalArgumentException.class, () -> p.isUnlocked(0));
        assertThrows(IllegalArgumentException.class, () -> p.isUnlocked(CoopCatalog.LEVEL_COUNT + 1));
    }

    @Test
    void levelsUnlockOnlyAfterPreviousLevelCleared() {
        CoopProgress p = new CoopProgress();
        assertTrue(p.isUnlocked(1), "第 1 关始终解锁");
        for (int n = 2; n <= CoopCatalog.LEVEL_COUNT; n++) {
            assertFalse(p.isUnlocked(n), "第 " + n + " 关初始应锁定");
        }
        assertTrue(p.recordClear(1, 1, 90.0, 0));
        assertTrue(p.isUnlocked(2), "通过第 1 关后解锁第 2 关");
        assertFalse(p.isUnlocked(3), "第 3 关仍需通过第 2 关");
        assertTrue(p.recordClear(2, 2, 70.0, 3));
        assertTrue(p.isUnlocked(3));
        assertFalse(p.isUnlocked(4));
        // 直接通关后面的关卡（例如测试 / 外部修改）只解锁它的下一关
        assertTrue(p.recordClear(4, 1, 99.0, 1));
        assertTrue(p.isUnlocked(5));
        assertFalse(p.isUnlocked(4), "第 4 关仍需先通过第 3 关");
    }

    @Test
    void recordClearKeepsBestOfEachMetric() {
        CoopProgress p = new CoopProgress();
        assertTrue(p.recordClear(1, 1, 80.0, 2));
        assertEquals(1, p.totalStars());
        assertEquals(1, p.clearedCount());
        // 更慢、更少晶石、星数相同：不刷新
        assertFalse(p.recordClear(1, 1, 95.0, 1));
        assertEquals(1, p.starsOf(1));
        assertEquals(80.0, p.bestTimeOf(1));
        assertEquals(2, p.bestCrystalsOf(1));
        // 星更多、晶石更多、更快：全面刷新
        assertTrue(p.recordClear(1, 3, 42.5, 4));
        assertEquals(3, p.starsOf(1));
        assertEquals(42.5, p.bestTimeOf(1));
        assertEquals(4, p.bestCrystalsOf(1));
        assertEquals(3, p.totalStars());
        // 只刷新最快用时
        assertTrue(p.recordClear(1, 1, 30.0, 0));
        assertEquals(3, p.starsOf(1));
        assertEquals(30.0, p.bestTimeOf(1));
        assertEquals(4, p.bestCrystalsOf(1));
        // 非正用时与越界星数被夹住，不污染记录
        assertFalse(p.recordClear(1, 3, 0.0, 0));
        assertFalse(p.recordClear(1, 99, Double.NaN, 0));
        assertEquals(3, p.starsOf(1));
    }

    @Test
    void resetClearsEverything() {
        CoopProgress p = new CoopProgress();
        p.recordClear(1, 3, 30.0, 4);
        p.reset();
        assertEquals(0, p.totalStars());
        assertEquals(0, p.clearedCount());
        assertEquals(0.0, p.bestTimeOf(1));
    }
}
