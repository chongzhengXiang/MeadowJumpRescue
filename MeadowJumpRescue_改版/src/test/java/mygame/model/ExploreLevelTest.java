package mygame.model;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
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
        assertEquals(3, ExploreCatalog.LEVEL_COUNT);
        ExploreLevel level = ExploreCatalog.level(1);
        assertEquals(1, level.id());
        assertFalse(level.name().isBlank());
        assertEquals(1600, level.worldWidth());
        assertTrue(level.worldWidth() > GameConfig.WORLD_WIDTH, "探索关必须比单屏宽");
        assertFalse(level.platforms().isEmpty());
        assertFalse(level.checkpoints().isEmpty(), "A 阶段要求首关带检查点");
        assertFalse(level.sections().isEmpty());
        assertFalse(level.coins().isEmpty());
        // C1 评价：第 1 关三星线改为 22.0 秒（原 A 阶段占位 40.0 秒）
        assertEquals(22.0, level.parTimeSec());
        assertEquals(3, ExploreCatalog.STARS_PER_LEVEL);
        assertEquals(9, ExploreCatalog.MAX_STARS, "C3 三关 × 每关 3★");
        assertTrue(level.walls().isEmpty(), "第 1 关沿用钥匙闸门，没有可破坏藤蔓墙");
        assertTrue(level.plates().isEmpty() && level.timedGates().isEmpty(), "第 1 关没有压力板 / 限时藤门");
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
        for (int n = 1; n <= ExploreCatalog.LEVEL_COUNT; n++) {
            ExploreLevel level = ExploreCatalog.level(n);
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
                assertTrue(reached[i], "第 " + n + " 关平台无法从地面或其它可达平台跳达: " + platforms.get(i));
            }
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
        for (int n = 1; n <= ExploreCatalog.LEVEL_COUNT; n++) {
            ExploreLevel level = ExploreCatalog.level(n);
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
                assertTrue(onSurface, "第 " + n + " 关金币应落在某块平台顶或地面上: " + c);
            }
        }
    }

    @Test
    void sectionsAreOrderedAndSpawnsAreValid() {
        for (int n = 1; n <= ExploreCatalog.LEVEL_COUNT; n++) {
            ExploreLevel level = ExploreCatalog.level(n);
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
    }

    @Test
    void levelOneHasLightExplorationElements() {
        ExploreLevel level = ExploreCatalog.level(1);
        // 3 颗晶石：悬浮在平台上方、玩家原地起跳够得到（底部与平台顶的高差 ≤ 跳跃高度）
        assertEquals(3, level.pearls().size());
        for (ExploreLevel.CoinSpot pearl : level.pearls()) {
            int bottom = pearl.y() + ExploreLevel.PEARL_SIZE;
            boolean overPlatform = false;
            for (GameConfig.Platform p : level.platforms()) {
                boolean horizontallyOver = pearl.x() + ExploreLevel.PEARL_SIZE > p.x()
                        && pearl.x() < p.x() + p.width();
                if (horizontallyOver && p.y() - bottom >= 0 && p.y() - bottom <= JUMP_PEAK) {
                    overPlatform = true;
                }
            }
            assertTrue(overPlatform, "晶石应悬浮在可达平台上方（≤" + JUMP_PEAK + "px）: " + pearl);
        }
        // 1 把钥匙 + 1 道闸门，配对且钥匙在闸门左侧、更高处（支线）
        assertEquals(1, level.keys().size());
        assertEquals(1, level.gates().size());
        ExploreLevel.KeySpot key = level.keys().get(0);
        ExploreLevel.KeyGate gate = level.gates().get(0);
        assertTrue(key.x() + ExploreLevel.KEY_WIDTH < gate.x(), "钥匙应在闸门左侧");
        assertTrue(key.y() + ExploreLevel.KEY_HEIGHT < gate.y() + gate.height() - 60, "钥匙应在高台上（不在闸门同一高度层）");
        boolean keyOnPlatform = false;
        for (GameConfig.Platform p : level.platforms()) {
            if (p.y() == key.y() + ExploreLevel.KEY_HEIGHT
                    && key.x() + ExploreLevel.KEY_WIDTH > p.x() && key.x() < p.x() + p.width()) {
                keyOnPlatform = true;
            }
        }
        assertTrue(keyOnPlatform, "钥匙应放在某块平台顶上");
        // 闸门横跨主线、底边贴地，高度远超跳跃上限（不可跳过）
        assertEquals(GameConfig.GROUND_TOP, gate.y() + gate.height(), "闸门应立在地面上");
        assertTrue(gate.height() > JUMP_PEAK + Player.HEIGHT + 100, "闸门应高到无法跳过");
        Checkpoint cp = level.checkpoints().get(0);
        assertTrue(gate.x() > cp.x() + cp.width(), "闸门应在检查点右侧");
        assertTrue(gate.x() + gate.width() < level.goalX(), "闸门应在终点左侧");
        // 钥匙和闸门都在玩家可达的世界范围内
        assertTrue(key.x() >= 0 && key.x() + ExploreLevel.KEY_WIDTH <= level.worldWidth());
        assertTrue(gate.x() >= 0 && gate.x() + gate.width() <= level.worldWidth());
    }

    @Test
    void invalidCollectibleDataIsRejected() {
        int ground = GameConfig.GROUND_TOP;
        // 钥匙与闸门数量不一致
        org.junit.jupiter.api.Assertions.assertThrows(IllegalArgumentException.class,
                () -> new ExploreLevel(1, "x", 1600, 0, 60, ground - Player.HEIGHT,
                        List.of(), List.of(), List.of(), List.of(), List.of(),
                        1500, 0, 30.0,
                        List.of(new ExploreLevel.KeySpot(100, ground - ExploreLevel.KEY_HEIGHT)),
                        List.of()));
        // 晶石越界
        org.junit.jupiter.api.Assertions.assertThrows(IllegalArgumentException.class,
                () -> new ExploreLevel(1, "x", 1600, 0, 60, ground - Player.HEIGHT,
                        List.of(), List.of(), List.of(), List.of(),
                        List.of(new ExploreLevel.CoinSpot(1590, 100)),
                        1500, 0, 30.0));
        // 钥匙越界
        org.junit.jupiter.api.Assertions.assertThrows(IllegalArgumentException.class,
                () -> new ExploreLevel(1, "x", 1600, 0, 60, ground - Player.HEIGHT,
                        List.of(), List.of(), List.of(), List.of(), List.of(),
                        1500, 0, 30.0,
                        List.of(new ExploreLevel.KeySpot(1590, ground - ExploreLevel.KEY_HEIGHT)),
                        List.of(new ExploreLevel.KeyGate(100, 300, 40, 240))));
        // 闸门越界
        org.junit.jupiter.api.Assertions.assertThrows(IllegalArgumentException.class,
                () -> new ExploreLevel(1, "x", 1600, 0, 60, ground - Player.HEIGHT,
                        List.of(), List.of(), List.of(), List.of(), List.of(),
                        1500, 0, 30.0,
                        List.of(new ExploreLevel.KeySpot(100, ground - ExploreLevel.KEY_HEIGHT)),
                        List.of(new ExploreLevel.KeyGate(1580, 300, 40, 240))));
    }

    @Test
    void levelOneHasThreeAlignedRoomsCoveringWorld() {
        ExploreLevel level = ExploreCatalog.level(1);
        List<ExploreLevel.Room> rooms = level.rooms();
        assertEquals(3, rooms.size(), "第 1 关按 640/640/320 切成 3 个房间块");
        int[] xs = {0, 640, 1280};
        int[] widths = {640, 640, 320};
        String[] names = {"林间入口", "藤蔓高台", "终点林地"};
        int cursor = 0;
        for (int i = 0; i < rooms.size(); i++) {
            ExploreLevel.Room r = rooms.get(i);
            assertEquals(xs[i], r.x(), "房间 " + i + " 左边界");
            assertEquals(widths[i], r.width(), "房间 " + i + " 宽度");
            assertEquals(names[i], r.name());
            assertFalse(r.name().isBlank());
            assertEquals(0, r.x() % ExploreFog.CELL, "房间左边界须对齐 160 格");
            assertEquals(0, r.width() % ExploreFog.CELL, "房间宽度须对齐 160 格");
            assertEquals(cursor, r.x(), "房间块必须首尾相接");
            cursor = r.x() + r.width();
        }
        assertEquals(level.worldWidth(), cursor, "房间块须铺满整个世界宽度");
        // 内容对齐：出生与两颗晶石在房 1，检查点 / 钥匙 / 闸门在房 2，终点与第 3 颗晶石在房 3
        assertEquals(0, roomIndexOf(level, level.spawnX()));
        assertEquals(0, roomIndexOf(level, level.pearls().get(0).x()));
        assertEquals(0, roomIndexOf(level, level.pearls().get(1).x()));
        assertEquals(1, roomIndexOf(level, level.checkpoints().get(0).x()));
        assertEquals(1, roomIndexOf(level, level.keys().get(0).x()));
        assertEquals(1, roomIndexOf(level, level.gates().get(0).x()));
        assertEquals(2, roomIndexOf(level, level.goalX()));
        assertEquals(2, roomIndexOf(level, level.pearls().get(2).x()));
    }

    @Test
    void levelTwoIsValidWideLevel() {
        ExploreLevel level = ExploreCatalog.level(2);
        assertEquals(2, level.id());
        assertEquals("萤沼藤径", level.name());
        assertEquals(2560, level.worldWidth());
        assertEquals(2, level.themeIndex(), "第 2 关主题为萤沼秘境（下标 2）");
        assertEquals(40.0, level.parTimeSec());
        assertEquals(GameConfig.GROUND_TOP, level.spawnY() + Player.HEIGHT, "出生点应站在地面上");
        assertTrue(level.keys().isEmpty() && level.gates().isEmpty(), "第 2 关不设钥匙闸门");
        assertEquals(2, level.checkpoints().size());
        assertEquals(3, level.pearls().size());
        assertEquals(16, level.coins().size());
        assertEquals(2, level.walls().size());
        int enemyCount = 0;
        for (ExploreLevel.Section sec : level.sections()) {
            enemyCount += sec.spawns().size();
        }
        assertEquals(8, enemyCount);
        // 3 颗晶石都悬浮在可达平台上方（高差 ≤ JUMP_PEAK）
        for (ExploreLevel.CoinSpot pearl : level.pearls()) {
            int bottom = pearl.y() + ExploreLevel.PEARL_SIZE;
            boolean overPlatform = false;
            for (GameConfig.Platform p : level.platforms()) {
                boolean horizontallyOver = pearl.x() + ExploreLevel.PEARL_SIZE > p.x()
                        && pearl.x() < p.x() + p.width();
                if (horizontallyOver && p.y() - bottom >= 0 && p.y() - bottom <= JUMP_PEAK) {
                    overPlatform = true;
                }
            }
            assertTrue(overPlatform, "第 2 关晶石应悬浮在可达平台上方（≤" + JUMP_PEAK + "px）: " + pearl);
        }
    }

    @Test
    void levelTwoHasFourAlignedRoomsCoveringWorld() {
        ExploreLevel level = ExploreCatalog.level(2);
        List<ExploreLevel.Room> rooms = level.rooms();
        assertEquals(4, rooms.size(), "第 2 关按 640×4 切成 4 个房间块");
        String[] names = {"苔荫入口", "倒木栈道", "藤墙深谷", "萤火圣坛"};
        int cursor = 0;
        for (int i = 0; i < rooms.size(); i++) {
            ExploreLevel.Room r = rooms.get(i);
            assertEquals(cursor, r.x(), "房间块必须首尾相接");
            assertEquals(640, r.width(), "房间 " + i + " 宽度");
            assertEquals(names[i], r.name());
            assertEquals(0, r.x() % ExploreFog.CELL);
            cursor = r.x() + r.width();
        }
        assertEquals(level.worldWidth(), cursor, "房间块须铺满整个世界宽度");
        // 内容归属：房 1 出生+晶石 1；房 2 检查点 1；房 3 墙 1+检查点 2+晶石 2；房 4 墙 2+终点+晶石 3
        assertEquals(0, roomIndexOf(level, level.spawnX()));
        assertEquals(0, roomIndexOf(level, level.pearls().get(0).x()));
        assertEquals(1, roomIndexOf(level, level.checkpoints().get(0).x()));
        assertEquals(2, roomIndexOf(level, level.pearls().get(1).x()));
        assertEquals(2, roomIndexOf(level, level.walls().get(0).x()));
        assertEquals(2, roomIndexOf(level, level.checkpoints().get(1).x()));
        assertEquals(3, roomIndexOf(level, level.walls().get(1).x()));
        assertEquals(3, roomIndexOf(level, level.goalX()));
        assertEquals(3, roomIndexOf(level, level.pearls().get(2).x()));
    }

    @Test
    void levelTwoWallsBlockMainRouteAndNeedMultipleHits() {
        ExploreLevel level = ExploreCatalog.level(2);
        List<ExploreLevel.BreakWall> walls = level.walls();
        ExploreLevel.BreakWall w1 = walls.get(0);
        ExploreLevel.BreakWall w2 = walls.get(1);
        assertEquals(2, w1.hp(), "墙 1 两击破开");
        assertEquals(3, w2.hp(), "墙 2 三击破开");
        assertTrue(w2.x() > w1.x(), "墙按 x 升序");
        for (ExploreLevel.BreakWall w : walls) {
            assertEquals(GameConfig.GROUND_TOP, w.y() + w.height(), "墙应立在地面上");
            assertTrue(w.height() > JUMP_PEAK + Player.HEIGHT + 100, "墙应高到无法跳过: " + w);
            for (GameConfig.Platform p : level.platforms()) {
                assertTrue(p.y() > w.y() + JUMP_PEAK, "平台不应高到能翻越墙顶: " + p + " vs " + w);
            }
            for (Checkpoint cp : level.checkpoints()) {
                assertFalse(w.x() < cp.x() + cp.width() && w.x() + w.width() > cp.x(), "墙不应压住检查点: " + w);
            }
            assertTrue(w.x() + w.width() < level.goalX(), "墙应在终点左侧");
        }
        Checkpoint cp1 = level.checkpoints().get(0);
        Checkpoint cp2 = level.checkpoints().get(1);
        assertEquals(700, cp1.x());
        assertEquals(1800, cp2.x());
        assertEquals(GameConfig.GROUND_TOP, cp1.y() + cp1.height());
        assertEquals(GameConfig.GROUND_TOP, cp2.y() + cp2.height());
        assertTrue(cp1.x() + cp1.width() < w1.x(), "墙 1 应在检查点 1 右侧");
        assertTrue(w1.x() + w1.width() < cp2.x(), "墙 1 应在检查点 2 左侧");
        assertTrue(cp2.x() + cp2.width() < w2.x(), "墙 2 应在检查点 2 右侧");
        // 墙在主线地面路上（不悬空）：左右两侧地面连续
        assertEquals(240, w1.y());
        assertEquals(240, w2.y());
    }

    @Test
    void invalidWallDataIsRejected() {
        int ground = GameConfig.GROUND_TOP;
        assertThrows(IllegalArgumentException.class, () -> new ExploreLevel.BreakWall(0, 0, 0, 100, 2));
        assertThrows(IllegalArgumentException.class, () -> new ExploreLevel.BreakWall(0, 0, 40, 0, 2));
        assertThrows(IllegalArgumentException.class, () -> new ExploreLevel.BreakWall(0, 0, 40, 100, 0));
        assertThrows(IllegalArgumentException.class, () -> new ExploreLevel.BreakWall(0, 0, 40, 100, 10));
        // 墙越界（右缘超出 1600 / 底边超出 600）
        assertThrows(IllegalArgumentException.class,
                () -> buildWithWall(new ExploreLevel.BreakWall(1580, 240, 48, 300, 2)));
        assertThrows(IllegalArgumentException.class,
                () -> buildWithWall(new ExploreLevel.BreakWall(100, 400, 40, 300, 2)));
        // 合法墙可构造
        ExploreLevel ok = buildWithWall(new ExploreLevel.BreakWall(100, 240, 48, 300, 2));
        assertEquals(1, ok.walls().size());
        // null walls 列表拒
        assertThrows(IllegalArgumentException.class, () -> new ExploreLevel(1, "x", 1600, 0,
                60, ground - Player.HEIGHT, List.of(), List.of(), List.of(), List.of(), List.of(),
                1500, 0, 30.0, List.of(), List.of(),
                List.of(new ExploreLevel.Room(0, 1600, "全程")), null));
    }

    private static ExploreLevel buildWithWall(ExploreLevel.BreakWall wall) {
        int ground = GameConfig.GROUND_TOP;
        return new ExploreLevel(1, "x", 1600, 0, 60, ground - Player.HEIGHT,
                List.of(), List.of(), List.of(), List.of(), List.of(), 1500, 0, 30.0,
                List.of(), List.of(), List.of(new ExploreLevel.Room(0, 1600, "全程")),
                List.of(wall));
    }

    // ===================== C3 第 3 关：赤暮棘门 + 踩板限时藤门 =====================

    @Test
    void levelThreeIsValidWideLevel() {
        ExploreLevel level = ExploreCatalog.level(3);
        assertEquals(3, level.id());
        assertEquals("赤暮棘门", level.name());
        assertEquals(3200, level.worldWidth());
        assertEquals(3, level.themeIndex(), "第 3 关主题为赤暮荆棘（下标 3）");
        assertEquals(52.0, level.parTimeSec());
        assertEquals(GameConfig.GROUND_TOP, level.spawnY() + Player.HEIGHT, "出生点应站在地面上");
        assertTrue(level.keys().isEmpty() && level.gates().isEmpty(), "第 3 关不设钥匙闸门");
        assertTrue(level.walls().isEmpty(), "第 3 关不混可破坏藤蔓墙（只做新机制）");
        assertEquals(3, level.checkpoints().size());
        assertEquals(3, level.pearls().size());
        assertEquals(20, level.coins().size());
        assertEquals(15, level.platforms().size());
        assertEquals(2, level.plates().size());
        assertEquals(2, level.timedGates().size());
        int enemyCount = 0;
        for (ExploreLevel.Section sec : level.sections()) {
            enemyCount += sec.spawns().size();
        }
        assertEquals(12, enemyCount);
        assertEquals(12, level.sections().size(), "第 3 关 12 只敌人分布在 12 个区段");
        assertEquals(3130, level.goalX());
        // 3 颗晶石都悬浮在可达平台上方（高差 ≤ JUMP_PEAK）
        for (ExploreLevel.CoinSpot pearl : level.pearls()) {
            int bottom = pearl.y() + ExploreLevel.PEARL_SIZE;
            boolean overPlatform = false;
            for (GameConfig.Platform p : level.platforms()) {
                boolean horizontallyOver = pearl.x() + ExploreLevel.PEARL_SIZE > p.x()
                        && pearl.x() < p.x() + p.width();
                if (horizontallyOver && p.y() - bottom >= 0 && p.y() - bottom <= JUMP_PEAK) {
                    overPlatform = true;
                }
            }
            assertTrue(overPlatform, "第 3 关晶石应悬浮在可达平台上方（≤" + JUMP_PEAK + "px）: " + pearl);
        }
    }

    @Test
    void levelThreeHasFiveAlignedRoomsCoveringWorld() {
        ExploreLevel level = ExploreCatalog.level(3);
        List<ExploreLevel.Room> rooms = level.rooms();
        assertEquals(5, rooms.size(), "第 3 关按 640×5 切成 5 个房间块");
        String[] names = {"霞光草坡", "棘门初试", "刺藤峡谷", "赤霞高台", "暮棘祭坛"};
        int cursor = 0;
        for (int i = 0; i < rooms.size(); i++) {
            ExploreLevel.Room r = rooms.get(i);
            assertEquals(cursor, r.x(), "房间块必须首尾相接");
            assertEquals(640, r.width(), "房间 " + i + " 宽度");
            assertEquals(names[i], r.name());
            assertEquals(0, r.x() % ExploreFog.CELL);
            cursor = r.x() + r.width();
        }
        assertEquals(level.worldWidth(), cursor, "房间块须铺满整个世界宽度");
        // 内容归属：房 1 出生+晶石 1；房 2 检查点 1+板 1+门 1；房 3 检查点 2+晶石 2；
        // 房 4 高台；房 5 检查点 3+板 2+门 2+晶石 3+终点
        assertEquals(0, roomIndexOf(level, level.spawnX()));
        assertEquals(0, roomIndexOf(level, level.pearls().get(0).x()));
        assertEquals(1, roomIndexOf(level, level.checkpoints().get(0).x()));
        assertEquals(1, roomIndexOf(level, level.plates().get(0).x()));
        assertEquals(1, roomIndexOf(level, level.timedGates().get(0).x()));
        assertEquals(2, roomIndexOf(level, level.checkpoints().get(1).x()));
        assertEquals(2, roomIndexOf(level, level.pearls().get(1).x()));
        assertEquals(4, roomIndexOf(level, level.checkpoints().get(2).x()));
        assertEquals(4, roomIndexOf(level, level.plates().get(1).x()));
        assertEquals(4, roomIndexOf(level, level.timedGates().get(1).x()));
        assertEquals(4, roomIndexOf(level, level.pearls().get(2).x()));
        assertEquals(4, roomIndexOf(level, level.goalX()));
    }

    @Test
    void levelThreeTimedGatesStandOnGroundAndCannotBeSkipped() {
        ExploreLevel level = ExploreCatalog.level(3);
        List<ExploreLevel.PressurePlate> plates = level.plates();
        List<ExploreLevel.TimedGate> gates = level.timedGates();
        assertEquals(2, plates.size());
        assertEquals(2, gates.size());
        List<Checkpoint> cps = level.checkpoints();
        assertEquals(680, cps.get(0).x());
        assertEquals(1340, cps.get(1).x());
        assertEquals(2600, cps.get(2).x());
        for (int i = 0; i < gates.size(); i++) {
            ExploreLevel.TimedGate gate = gates.get(i);
            ExploreLevel.PressurePlate plate = plates.get(i);
            // 门立地、300 高、不可跳过，且所有平台都高到翻不过门顶
            assertEquals(240, gate.y());
            assertEquals(300, gate.height());
            assertEquals(48, gate.width());
            assertEquals(3000, gate.openMs());
            assertEquals(GameConfig.GROUND_TOP, gate.y() + gate.height(), "限时藤门应立在地面上");
            assertTrue(gate.height() > JUMP_PEAK + Player.HEIGHT + 100, "限时藤门应高到无法跳过: " + gate);
            for (GameConfig.Platform p : level.platforms()) {
                assertTrue(p.y() > gate.y() + JUMP_PEAK, "平台不应高到能翻越限时藤门顶: " + p + " vs " + gate);
            }
            // 板贴地、在门左侧、3 秒内跑得到
            assertEquals(GameConfig.GROUND_TOP, plate.y() + plate.height(), "压力板应贴地: " + plate);
            assertEquals(64, plate.width());
            assertEquals(8, plate.height());
            assertTrue(plate.x() + plate.width() < gate.x(), "压力板应在对应限时藤门左侧");
            int gap = gate.x() - (plate.x() + plate.width());
            assertTrue(gap <= 240, "板到门间距应 ≤ 240px（3 秒内从容通过）: gap=" + gap);
            // 不压检查点 / 终点
            for (Checkpoint cp : cps) {
                assertFalse(plate.x() < cp.x() + cp.width() && plate.x() + plate.width() > cp.x(),
                        "压力板不应压住检查点: " + plate);
                assertFalse(gate.x() < cp.x() + cp.width() && gate.x() + gate.width() > cp.x(),
                        "限时藤门不应压住检查点: " + gate);
            }
            assertTrue(plate.x() > level.spawnX() && plate.x() + plate.width() < level.goalX());
            assertTrue(gate.x() + gate.width() < level.goalX(), "限时藤门应在终点左侧");
            // 两座门按 x 升序
            if (i > 0) {
                assertTrue(gate.x() > gates.get(i - 1).x(), "限时藤门应按 x 升序");
                assertTrue(plate.x() > plates.get(i - 1).x(), "压力板应按 x 升序");
            }
            // 门 1 之后有检查点 2、门 2 之前有检查点 3，重开不必回头穿门
            if (i == 0) {
                assertTrue(gate.x() + gate.width() < cps.get(1).x(), "检查点 2 应在门 1 之后");
                assertTrue(cps.get(0).x() + cps.get(0).width() < gate.x(), "检查点 1 应在门 1 之前");
            } else {
                assertTrue(cps.get(2).x() + cps.get(2).width() < gate.x(), "检查点 3 应在门 2 之前");
            }
        }
        assertEquals(1210, gates.get(0).x());
        assertEquals(2880, gates.get(1).x());
        assertEquals(1050, plates.get(0).x());
        assertEquals(2700, plates.get(1).x());
    }

    @Test
    void invalidTimedGateDataIsRejected() {
        int ground = GameConfig.GROUND_TOP;
        // 记录自身校验
        assertThrows(IllegalArgumentException.class, () -> new ExploreLevel.PressurePlate(0, 0, 0, 8));
        assertThrows(IllegalArgumentException.class, () -> new ExploreLevel.PressurePlate(0, 0, 64, 0));
        assertThrows(IllegalArgumentException.class, () -> new ExploreLevel.TimedGate(0, 0, 0, 300, 3000));
        assertThrows(IllegalArgumentException.class, () -> new ExploreLevel.TimedGate(0, 0, 48, 0, 3000));
        assertThrows(IllegalArgumentException.class, () -> new ExploreLevel.TimedGate(0, 0, 48, 300, 999));
        assertThrows(IllegalArgumentException.class, () -> new ExploreLevel.TimedGate(0, 0, 48, 300, 8001));
        // 合法边界
        assertEquals(1000, new ExploreLevel.TimedGate(0, 0, 48, 300, 1000).openMs());
        assertEquals(8000, new ExploreLevel.TimedGate(0, 0, 48, 300, 8000).openMs());
        // 板门数量不等
        assertThrows(IllegalArgumentException.class, () -> buildWithGate(
                List.of(new ExploreLevel.PressurePlate(100, 532, 64, 8)), List.of()));
        assertThrows(IllegalArgumentException.class, () -> buildWithGate(
                List.of(), List.of(new ExploreLevel.TimedGate(300, 240, 48, 300, 3000))));
        // null 列表
        assertThrows(IllegalArgumentException.class, () -> buildWithGate(null, List.of()));
        assertThrows(IllegalArgumentException.class, () -> buildWithGate(List.of(), null));
        // 板越界（右缘超出 1600 / 底边超出 600）
        assertThrows(IllegalArgumentException.class, () -> buildWithGate(
                List.of(new ExploreLevel.PressurePlate(1560, 532, 64, 8)),
                List.of(new ExploreLevel.TimedGate(300, 240, 48, 300, 3000))));
        assertThrows(IllegalArgumentException.class, () -> buildWithGate(
                List.of(new ExploreLevel.PressurePlate(100, 600, 64, 8)),
                List.of(new ExploreLevel.TimedGate(300, 240, 48, 300, 3000))));
        // 门越界（右缘超出 1600 / 底边超出 600）
        assertThrows(IllegalArgumentException.class, () -> buildWithGate(
                List.of(new ExploreLevel.PressurePlate(100, 532, 64, 8)),
                List.of(new ExploreLevel.TimedGate(1570, 240, 48, 300, 3000))));
        assertThrows(IllegalArgumentException.class, () -> buildWithGate(
                List.of(new ExploreLevel.PressurePlate(100, 532, 64, 8)),
                List.of(new ExploreLevel.TimedGate(300, 400, 48, 300, 3000))));
        // 合法板门可构造
        ExploreLevel ok = buildWithGate(
                List.of(new ExploreLevel.PressurePlate(100, 532, 64, 8)),
                List.of(new ExploreLevel.TimedGate(300, 240, 48, 300, 3000)));
        assertEquals(1, ok.plates().size());
        assertEquals(1, ok.timedGates().size());
    }

    private static ExploreLevel buildWithGate(List<ExploreLevel.PressurePlate> plates,
                                              List<ExploreLevel.TimedGate> gates) {
        int ground = GameConfig.GROUND_TOP;
        return new ExploreLevel(1, "x", 1600, 0, 60, ground - Player.HEIGHT,
                List.of(), List.of(), List.of(), List.of(), List.of(), 1500, 0, 30.0,
                List.of(), List.of(), List.of(new ExploreLevel.Room(0, 1600, "全程")),
                List.of(), plates, gates);
    }

    @Test
    void defaultConstructorsUseSingleWholeRoom() {
        int ground = GameConfig.GROUND_TOP;
        // 旧 14 参构造（不带钥匙 / 闸门）
        ExploreLevel legacy = new ExploreLevel(1, "旧构造", 1600, 0,
                60, ground - Player.HEIGHT,
                List.of(), List.of(), List.of(), List.of(), List.of(), 1500, 0, 30.0);
        assertEquals(List.of(new ExploreLevel.Room(0, 1600, "全程")), legacy.rooms());
        // 15 参构造（带钥匙 / 闸门）
        ExploreLevel legacyKeys = new ExploreLevel(1, "旧构造", 1600, 0,
                60, ground - Player.HEIGHT,
                List.of(), List.of(), List.of(), List.of(), List.of(),
                1500, 0, 30.0, List.of(), List.of());
        assertEquals(List.of(new ExploreLevel.Room(0, 1600, "全程")), legacyKeys.rooms());
        assertTrue(legacyKeys.walls().isEmpty(), "旧 17 参构造没有可破坏藤蔓墙");
        assertTrue(legacyKeys.plates().isEmpty(), "旧 18 参构造没有压力板");
        assertTrue(legacyKeys.timedGates().isEmpty(), "旧 18 参构造没有限时藤门");
        // 世界宽度不是 160 整数倍时，默认单块右缘 = worldWidth 仍合法
        ExploreLevel odd = new ExploreLevel(1, "非整格宽", 1601, 0,
                60, ground - Player.HEIGHT,
                List.of(), List.of(), List.of(), List.of(), List.of(), 1500, 0, 30.0);
        assertEquals(1, odd.rooms().size());
        assertEquals(1601, odd.rooms().get(0).width());
    }

    @Test
    void invalidRoomLayoutsAreRejected() {
        int ground = GameConfig.GROUND_TOP;
        // 空列表 / null
        assertThrows(IllegalArgumentException.class, () -> new ExploreLevel(1, "x", 1600, 0,
                60, ground - Player.HEIGHT, List.of(), List.of(), List.of(), List.of(), List.of(),
                1500, 0, 30.0, List.of(), List.of(), List.of()));
        assertThrows(IllegalArgumentException.class, () -> new ExploreLevel(1, "x", 1600, 0,
                60, ground - Player.HEIGHT, List.of(), List.of(), List.of(), List.of(), List.of(),
                1500, 0, 30.0, List.of(), List.of(), null));
        // 缺口（[0,640) 与 [800,1600) 之间有 160px 空档）
        assertThrows(IllegalArgumentException.class, () -> new ExploreLevel(1, "x", 1600, 0,
                60, ground - Player.HEIGHT, List.of(), List.of(), List.of(), List.of(), List.of(),
                1500, 0, 30.0, List.of(), List.of(), List.of(
                        new ExploreLevel.Room(0, 640, "a"),
                        new ExploreLevel.Room(800, 800, "b"))));
        // 重叠（第二块从 640 开始但第一块宽 800）
        assertThrows(IllegalArgumentException.class, () -> new ExploreLevel(1, "x", 1600, 0,
                60, ground - Player.HEIGHT, List.of(), List.of(), List.of(), List.of(), List.of(),
                1500, 0, 30.0, List.of(), List.of(), List.of(
                        new ExploreLevel.Room(0, 800, "a"),
                        new ExploreLevel.Room(640, 960, "b"))));
        // 未铺满（只覆盖到 1280）
        assertThrows(IllegalArgumentException.class, () -> new ExploreLevel(1, "x", 1600, 0,
                60, ground - Player.HEIGHT, List.of(), List.of(), List.of(), List.of(), List.of(),
                1500, 0, 30.0, List.of(), List.of(), List.of(
                        new ExploreLevel.Room(0, 640, "a"),
                        new ExploreLevel.Room(640, 640, "b"))));
        // 越界（右缘超过世界宽）
        assertThrows(IllegalArgumentException.class, () -> new ExploreLevel(1, "x", 1600, 0,
                60, ground - Player.HEIGHT, List.of(), List.of(), List.of(), List.of(), List.of(),
                1500, 0, 30.0, List.of(), List.of(), List.of(
                        new ExploreLevel.Room(0, 1600, "a"),
                        new ExploreLevel.Room(1600, 160, "b"))));
        // 未对齐 160 的起点
        assertThrows(IllegalArgumentException.class, () -> new ExploreLevel(1, "x", 1600, 0,
                60, ground - Player.HEIGHT, List.of(), List.of(), List.of(), List.of(), List.of(),
                1500, 0, 30.0, List.of(), List.of(), List.of(
                        new ExploreLevel.Room(0, 640, "a"),
                        new ExploreLevel.Room(700, 900, "b"))));
        // 未对齐 160 的宽度（且右缘 != worldWidth）
        assertThrows(IllegalArgumentException.class, () -> new ExploreLevel(1, "x", 1600, 0,
                60, ground - Player.HEIGHT, List.of(), List.of(), List.of(), List.of(), List.of(),
                1500, 0, 30.0, List.of(), List.of(), List.of(
                        new ExploreLevel.Room(0, 400, "a"))));
        // 空名
        assertThrows(IllegalArgumentException.class, () -> new ExploreLevel(1, "x", 1600, 0,
                60, ground - Player.HEIGHT, List.of(), List.of(), List.of(), List.of(), List.of(),
                1500, 0, 30.0, List.of(), List.of(), List.of(
                        new ExploreLevel.Room(0, 1600, " "))));
        // 乱序传入会被排序后接受
        ExploreLevel shuffled = new ExploreLevel(1, "x", 1600, 0,
                60, ground - Player.HEIGHT, List.of(), List.of(), List.of(), List.of(), List.of(),
                1500, 0, 30.0, List.of(), List.of(), List.of(
                        new ExploreLevel.Room(1280, 320, "c"),
                        new ExploreLevel.Room(0, 640, "a"),
                        new ExploreLevel.Room(640, 640, "b")));
        assertEquals(List.of(0, 640, 1280),
                List.of(shuffled.rooms().get(0).x(), shuffled.rooms().get(1).x(), shuffled.rooms().get(2).x()));
    }

    private static int roomIndexOf(ExploreLevel level, int worldX) {
        List<ExploreLevel.Room> rooms = level.rooms();
        for (int i = 0; i < rooms.size(); i++) {
            ExploreLevel.Room r = rooms.get(i);
            if (worldX >= r.x() && worldX < r.x() + r.width()) {
                return i;
            }
        }
        return -1;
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
