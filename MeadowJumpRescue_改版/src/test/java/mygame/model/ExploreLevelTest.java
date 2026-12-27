package mygame.model;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import org.junit.jupiter.api.Test;

/**
 * 探索闯关关卡表与关卡数据合法性测试（A 阶段第 1 关「林间小道」）。
 */
class ExploreLevelTest {

    private static final int JUMP_PEAK = 105;
    private static final int MAX_GAP_X = 110;

    @Test
    void levelOneIsValidWideLevel() {
        assertEquals(1, ExploreCatalog.LEVEL_COUNT);
        ExploreLevel level = ExploreCatalog.level(1);
        assertEquals(1, level.id());
        assertFalse(level.name().isBlank());
        assertEquals(1600, level.worldWidth());
        assertTrue(level.worldWidth() > GameConfig.WORLD_WIDTH, "探索关必须比单屏宽");
        assertFalse(level.platforms().isEmpty());
        assertFalse(level.checkpoints().isEmpty(), "A 阶段要求首关带检查点");
        assertFalse(level.sections().isEmpty());
        assertFalse(level.coins().isEmpty());
        assertEquals(40.0, level.parTimeSec());
        // 出生点在左侧且在世界内
        assertTrue(level.spawnX() >= 0 && level.spawnX() + Player.WIDTH <= level.worldWidth());
        assertEquals(GameConfig.GROUND_TOP, level.spawnY() + Player.HEIGHT, "出生点应站在地面上");
    }

    @Test
    void goalIsAtTheFarRightAndInsideWorld() {
        ExploreLevel level = ExploreCatalog.level(1);
        assertTrue(level.goalX() > level.worldWidth() / 2, "终点应在右半张地图");
        assertTrue(level.goalX() + ExploreLevel.GOAL_WIDTH <= level.worldWidth());
        assertTrue(level.goalY() >= 0 && level.goalY() + ExploreLevel.GOAL_HEIGHT <= GameConfig.WORLD_HEIGHT);
        assertEquals(GameConfig.GROUND_TOP, level.goalY() + ExploreLevel.GOAL_HEIGHT, "终点旗应立在地面上");
    }

    @Test
    void checkpointsAreSortedAndStandOnGround() {
        ExploreLevel level = ExploreCatalog.level(1);
        List<Checkpoint> cps = level.checkpoints();
        for (int i = 0; i < cps.size(); i++) {
            Checkpoint cp = cps.get(i);
            if (i > 0) {
                assertTrue(cp.x() > cps.get(i - 1).x(), "检查点应按 x 升序且不重叠");
            }
            assertTrue(cp.x() >= 0 && cp.x() + cp.width() <= level.worldWidth());
            assertEquals(GameConfig.GROUND_TOP, cp.y() + cp.height(), "检查点旗应立在地面上");
            assertTrue(cp.x() > level.spawnX() && cp.x() < level.goalX(), "检查点应在出生点与终点之间");
        }
    }

    @Test
    void platformsStayInBoundsAndAreReachableByJumpChains() {
        ExploreLevel level = ExploreCatalog.level(1);
        List<GameConfig.Platform> platforms = level.platforms();
        for (GameConfig.Platform p : platforms) {
            assertTrue(p.x() >= 0 && p.x() + p.width() <= level.worldWidth(), "平台不能越出世界: " + p);
            assertTrue(p.y() >= 0 && p.y() + p.height() <= GameConfig.WORLD_HEIGHT, "平台不能越出世界: " + p);
        }
        // 从地面做可达性 BFS：能从已到达的支撑面（地面或可达平台）跳到 / 落到该平台才算可达
        boolean[] reached = new boolean[platforms.size()];
        boolean progress = true;
        while (progress) {
            progress = false;
            for (int i = 0; i < platforms.size(); i++) {
                if (reached[i]) {
                    continue;
                }
                GameConfig.Platform p = platforms.get(i);
                if (canReach(GameConfig.GROUND_TOP, 0, level.worldWidth(), p)) {
                    reached[i] = true;
                    progress = true;
                    continue;
                }
                for (int j = 0; j < platforms.size() && !reached[i]; j++) {
                    if (reached[j] && canReach(platforms.get(j).y(), platforms.get(j).x(),
                            platforms.get(j).width(), p)) {
                        reached[i] = true;
                        progress = true;
                    }
                }
            }
        }
        for (int i = 0; i < platforms.size(); i++) {
            assertTrue(reached[i], "平台无法从地面或其它可达平台跳达: " + platforms.get(i));
        }
    }

    /** 从支撑面（顶 y = supportTop，x 范围 [supportX, supportX+supportW)）出发能否上到 / 落到平台 p。 */
    private static boolean canReach(int supportTop, int supportX, int supportW, GameConfig.Platform p) {
        int rise = supportTop - p.y(); // 向上为正、向下为负
        if (rise > JUMP_PEAK) {
            return false;
        }
        int gap = Math.max(0, Math.max(p.x() - (supportX + supportW), supportX - (p.x() + p.width())));
        if (rise < 0 && gap > MAX_GAP_X * 2) {
            return false; // 向下落也只接受附近平台，避免"从任意高处飘下来"的假可达
        }
        return gap <= MAX_GAP_X;
    }

    @Test
    void coinsStayInBoundsAndSitOnWalkableTops() {
        ExploreLevel level = ExploreCatalog.level(1);
        for (ExploreLevel.CoinSpot c : level.coins()) {
            assertTrue(c.x() >= 0 && c.x() + Coin.SIZE <= level.worldWidth(), "金币越界: " + c);
            assertTrue(c.y() >= 0 && c.y() + Coin.SIZE <= GameConfig.GROUND_TOP, "金币不应埋进地面: " + c);
            int bottom = c.y() + Coin.SIZE;
            boolean onSurface = bottom == GameConfig.GROUND_TOP;
            for (GameConfig.Platform p : level.platforms()) {
                boolean overX = c.x() + Coin.SIZE > p.x() && c.x() < p.x() + p.width();
                if (overX && bottom == p.y()) {
                    onSurface = true;
                    break;
                }
            }
            assertTrue(onSurface, "金币应落在某块平台顶或地面上: " + c);
        }
    }

    @Test
    void sectionsAreOrderedAndSpawnsAreValid() {
        ExploreLevel level = ExploreCatalog.level(1);
        List<ExploreLevel.Section> sections = level.sections();
        int prevStart = -1;
        for (ExploreLevel.Section sec : sections) {
            assertTrue(sec.startX() > prevStart, "区段 startX 应严格递增");
            prevStart = sec.startX();
            assertTrue(!sec.spawns().isEmpty(), "区段不应为空");
            for (ExploreLevel.EnemySpawn sp : sec.spawns()) {
                assertNotNull(sp.kind());
                assertTrue(sp.x() >= 0 && sp.x() < level.worldWidth(), "敌人出生点越界: " + sp);
                assertTrue(sp.direction() == -1 || sp.direction() == 1);
                if (sp.kind() == EnemyKind.BAT) {
                    assertTrue(sp.y() >= GameConfig.BAT_BAND_TOP - 10
                                    && sp.y() + Bat.HEIGHT <= GameConfig.BAT_BAND_BOTTOM + 10,
                            "蝙蝠落点应在可及飞行带内: " + sp);
                } else {
                    assertTrue(sp.y() + enemyHeight(sp.kind()) <= GameConfig.GROUND_TOP,
                            "地面敌人不能出生在地面以下: " + sp);
                }
            }
        }
    }

    @Test
    void invalidLevelArgumentsAreRejected() {
        org.junit.jupiter.api.Assertions.assertThrows(IllegalArgumentException.class,
                () -> ExploreCatalog.level(0));
        org.junit.jupiter.api.Assertions.assertThrows(IllegalArgumentException.class,
                () -> ExploreCatalog.level(ExploreCatalog.LEVEL_COUNT + 1));
        org.junit.jupiter.api.Assertions.assertThrows(IllegalArgumentException.class,
                () -> new ExploreLevel(1, "x", 799, 0, 0, 0, List.of(), List.of(), List.of(),
                        List.of(), List.of(), 0, 0, 10.0));
    }

    private static int enemyHeight(EnemyKind kind) {
        return switch (kind) {
            case BAT -> Bat.HEIGHT;
            case TURTLE -> Turtle.HEIGHT;
            case SLIME -> Slime.HEIGHT;
            case HEDGEHOG -> Hedgehog.HEIGHT;
        };
    }
}
