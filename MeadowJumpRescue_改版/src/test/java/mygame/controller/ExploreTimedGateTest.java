package mygame.controller;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import mygame.model.Checkpoint;
import mygame.model.Enemy;
import mygame.model.EnemyKind;
import mygame.model.ExploreCatalog;
import mygame.model.ExploreLevel;
import mygame.model.GameConfig;
import mygame.model.GameState;
import mygame.model.Player;
import mygame.model.Slime;
import mygame.model.Weapon;
import org.junit.jupiter.api.Test;

/**
 * 探索闯关 C3 踩板限时藤门测试（控制器级）：未开启阻挡、踩板开门与 3 秒倒计时、
 * 站板刷新 / 上升沿时间戳、穿门、关门推出、检查点重开复位、受伤清板状态、暂停冻结计时、
 * 无棘门关卡安全访问，以及第 3 关缩略通关走查。
 */
class ExploreTimedGateTest {

    private static final int GROUND = GameConfig.GROUND_TOP;
    private static final int OPEN_MS = 3000;

    // ===================== 工具 =====================

    /** 1600 宽试验场：一块压力板 (plateX,532,64×8) + 一座限时藤门 (gateX,240,48×300)。 */
    private static ExploreLevel gateArena(int plateX, int gateX, int openMs,
                                          List<ExploreLevel.EnemySpawn> spawns,
                                          List<Checkpoint> checkpoints) {
        return new ExploreLevel(1, "棘门试验场", 1600, 0,
                60, GROUND - Player.HEIGHT,
                List.of(), checkpoints,
                spawns.isEmpty() ? List.of() : List.of(new ExploreLevel.Section(0, spawns)),
                List.of(), List.of(),
                1560, GROUND - ExploreLevel.GOAL_HEIGHT, 30.0,
                List.of(), List.of(),
                List.of(new ExploreLevel.Room(0, 1600, "全程")),
                List.of(),
                List.of(new ExploreLevel.PressurePlate(plateX, 532, 64, 8)),
                List.of(new ExploreLevel.TimedGate(gateX, 240, 48, 300, openMs)));
    }

    private static ExploreController controller(ExploreLevel level) {
        return new ExploreController(level, -1, null, Weapon.SWORD);
    }

    private static void pinPlayerAt(Player p, int x) {
        p.x = x;
        p.y = GROUND - Player.HEIGHT;
        p.onGround = true;
        p.vy = 0;
    }

    private static void standOnPlate(ExploreController c, int plateX) {
        pinPlayerAt(c.player(), plateX + 20);
    }

    private static void waitSpawned(ExploreController c) {
        for (int i = 0; i < 45; i++) {
            c.stepFrame();
        }
    }

    private static Enemy onlySpawned(ExploreController c) {
        return c.enemies().stream().filter(e -> e.spawned).findFirst().orElseThrow();
    }

    // ===================== 阻挡 / 开门 / 计时 =====================

    @Test
    void closedGateBlocksPlayerAndRecordsBlockedTime() {
        ExploreController c = controller(gateArena(100, 360, OPEN_MS, List.of(), List.of()));
        Player p = c.player();
        // 从板右侧出发向右走向关闭的棘门（不经过压力板）
        pinPlayerAt(p, 250);
        c.input().setRight(true);
        for (int i = 0; i < 90; i++) {
            c.stepFrame();
        }
        c.input().setRight(false);
        assertTrue(p.x <= 360 - Player.WIDTH + 1e-6, "关闭的棘门应挡住玩家，实际 x=" + p.x);
        ExploreSnapshot s = c.snapshot();
        assertEquals(1, s.timedGates().size());
        ExploreSnapshot.TimedGateView gv = s.timedGates().get(0);
        assertEquals(360, gv.x());
        assertEquals(240, gv.y());
        assertEquals(48, gv.width());
        assertEquals(300, gv.height());
        assertFalse(gv.open());
        assertEquals(0.0, gv.remainMs(), 1e-9);
        assertEquals(OPEN_MS, gv.openMs());
        assertEquals(1, s.plates().size());
        ExploreSnapshot.PlateView pv = s.plates().get(0);
        assertEquals(100, pv.x());
        assertEquals(532, pv.y());
        assertEquals(64, pv.width());
        assertEquals(8, pv.height());
        assertFalse(pv.pressed(), "玩家没踩板");
        assertTrue(s.timedGateBlockedAtMs() >= 0, "撞上关着的棘门应记录提示时刻");
        assertEquals(-1.0, s.platePressedAtMs(), 1e-9);
        assertFalse(c.isTimedGateOpen(0));
        assertEquals(0, c.timedGatesOpen());
        assertEquals(0.0, c.timedGateRemainMs(0), 1e-9);
        assertFalse(c.isPlatePressed(0));
    }

    @Test
    void steppingOnPlateOpensGateForThreeSeconds() {
        ExploreController c = controller(gateArena(100, 360, OPEN_MS, List.of(), List.of()));
        Player p = c.player();
        standOnPlate(c, 100);
        c.stepFrame();
        ExploreSnapshot s = c.snapshot();
        assertTrue(s.plates().get(0).pressed(), "踩上板当帧应标记 pressed");
        assertTrue(s.timedGates().get(0).open(), "踩板当帧棘门应开启");
        assertEquals(OPEN_MS, s.timedGates().get(0).remainMs(), 1e-6, "刚踩上时应剩满 openMs");
        assertTrue(s.platePressedAtMs() >= 0, "上升沿应记录 platePressedAtMs");
        assertEquals(s.elapsedMs(), s.platePressedAtMs(), 1e-9);
        assertTrue(c.isTimedGateOpen(0));
        assertEquals(1, c.timedGatesOpen());
        assertEquals(OPEN_MS, c.timedGateRemainMs(0), 1e-6);

        // 离开板：剩余 3.0s 内仍开（178 帧 ≈ 2966.7ms），到 180 帧（3000ms）关闭
        pinPlayerAt(p, 250);
        for (int i = 0; i < 178; i++) {
            c.stepFrame();
        }
        assertTrue(c.isTimedGateOpen(0), "离开压力板 3 秒内棘门应保持开启");
        assertTrue(c.snapshot().timedGates().get(0).open());
        assertTrue(c.snapshot().timedGates().get(0).remainMs() > 0);
        assertFalse(c.isPlatePressed(0), "离开板后 pressed 应归 false");
        c.stepFrame();
        c.stepFrame();
        ExploreSnapshot closed = c.snapshot();
        assertFalse(closed.timedGates().get(0).open(), "3 秒到后棘门应自动关闭");
        assertEquals(0.0, closed.timedGates().get(0).remainMs(), 1e-9);
        assertEquals(0, c.timedGatesOpen());
        assertFalse(c.isTimedGateOpen(0));
    }

    @Test
    void standingOnPlateRefreshesTimerAndReenterUpdatesRisingEdgeOnly() {
        ExploreController c = controller(gateArena(100, 360, OPEN_MS, List.of(), List.of()));
        Player p = c.player();
        standOnPlate(c, 100);
        c.stepFrame();
        double firstEdge = c.platePressedAtMs();
        assertTrue(firstEdge >= 0);

        // 一直站在板上 240 帧（4 秒 > openMs）：每帧刷新，门始终打开
        for (int i = 0; i < 240; i++) {
            c.stepFrame();
            assertTrue(c.isTimedGateOpen(0), "站在板上应持续刷新开启时间");
            assertEquals(OPEN_MS, c.snapshot().timedGates().get(0).remainMs(), 1e-6);
        }
        assertEquals(firstEdge, c.platePressedAtMs(), 1e-9, "持续站板不应反复刷新上升沿时间戳");

        // 离开后仍有完整 3 秒
        pinPlayerAt(p, 250);
        for (int i = 0; i < 178; i++) {
            c.stepFrame();
        }
        assertTrue(c.isTimedGateOpen(0), "离开后重新从 3 秒计时");
        c.stepFrame();
        c.stepFrame();
        assertFalse(c.isTimedGateOpen(0));

        // 再次踩板：上升沿更新、棘门重新开启
        standOnPlate(c, 100);
        c.stepFrame();
        assertTrue(c.isTimedGateOpen(0), "再次踩板应重新开启");
        assertTrue(c.platePressedAtMs() > firstEdge, "再次踩板应刷新 platePressedAtMs");
        assertEquals(c.snapshot().elapsedMs(), c.platePressedAtMs(), 1e-9);
    }

    @Test
    void walkingThroughOpenGateBeforeItCloses() {
        ExploreController c = controller(gateArena(100, 360, OPEN_MS, List.of(), List.of()));
        Player p = c.player();
        standOnPlate(c, 100);
        c.stepFrame();
        assertTrue(c.isTimedGateOpen(0));
        // 踩板后向右跑，穿门（门左 360、右 408）
        c.input().setRight(true);
        for (int i = 0; i < 100; i++) {
            c.stepFrame();
        }
        c.input().setRight(false);
        assertTrue(p.x > 360 + 48, "门开着时应能穿过棘门，实际 x=" + p.x);
        assertEquals(-1.0, c.snapshot().timedGateBlockedAtMs(), 1e-9, "开着时不应记撞门");
        assertTrue(c.isTimedGateOpen(0), "穿门时门应仍处于开启窗口");
    }

    @Test
    void gateClosingOnPlayerPushesToNearestSide() {
        ExploreController c = controller(gateArena(100, 360, OPEN_MS, List.of(), List.of()));
        Player p = c.player();
        standOnPlate(c, 100);
        c.stepFrame();
        // 把玩家钉在门矩形内偏右（中心 386 > 门中心 384 → 应被推到右侧）
        pinPlayerAt(p, 360 + 10);
        for (int i = 0; i < 179; i++) {
            c.stepFrame();
        }
        assertTrue(c.isTimedGateOpen(0), "179 帧（≈2983ms）时门仍开着");
        assertEquals(370, p.x, "门开着时玩家可留在门内");
        c.stepFrame(); // 第 180 帧 → 3000ms，门关闭并推出
        assertFalse(c.isTimedGateOpen(0));
        assertEquals(360 + 48, p.x, "关门瞬间卡在门内的玩家应按较近一侧推出");
        ExploreSnapshot s = c.snapshot();
        assertTrue(s.timedGateBlockedAtMs() >= 0, "关门推出应记录撞门时刻");
        assertEquals(s.elapsedMs(), s.timedGateBlockedAtMs(), 1e-9);
    }

    @Test
    void pausedControllerFreezesGateTimer() {
        ExploreController c = controller(gateArena(100, 360, OPEN_MS, List.of(), List.of()));
        standOnPlate(c, 100);
        c.stepFrame();
        double elapsedAtOpen = c.snapshot().elapsedMs();
        // 离开板再暂停：计时冻结，棘门保持开启；恢复后按剩余时间继续倒计时
        pinPlayerAt(c.player(), 250);
        c.setPaused(true);
        for (int i = 0; i < 240; i++) {
            c.stepFrame();
        }
        assertTrue(c.isTimedGateOpen(0), "暂停期间计时冻结，棘门应保持开启");
        assertEquals(elapsedAtOpen, c.snapshot().elapsedMs(), 1e-9);
        c.setPaused(false);
        for (int i = 0; i < 10; i++) {
            c.stepFrame();
        }
        assertTrue(c.isTimedGateOpen(0));
        assertEquals(OPEN_MS - 10 * GameConfig.FRAME_MS, c.timedGateRemainMs(0), 1e-6);
    }

    // ===================== 重开 / 受伤 =====================

    @Test
    void checkpointRestartResetsAllGatesAndPlates() {
        ExploreController c = new ExploreController(ExploreCatalog.level(3), 1, null, Weapon.SWORD);
        c.player().invincibleFrames = 1_000_000;
        assertEquals(1, c.activeCheckpoint(), "从检查点 2 重开");
        ExploreSnapshot s = c.snapshot();
        assertEquals(2, s.timedGates().size());
        assertEquals(2, s.plates().size());
        for (ExploreSnapshot.TimedGateView gv : s.timedGates()) {
            assertFalse(gv.open(), "重开时全部棘门应为关闭");
            assertEquals(0.0, gv.remainMs(), 1e-9);
        }
        for (ExploreSnapshot.PlateView pv : s.plates()) {
            assertFalse(pv.pressed(), "重开时所有压力板未踩");
        }
        assertEquals(-1.0, s.platePressedAtMs(), 1e-9);
        assertEquals(-1.0, s.timedGateBlockedAtMs(), 1e-9);
        assertEquals(0, c.timedGatesOpen());

        // 检查点 2 在门 1 右侧；回头踩板 1 仍可重新开门 1
        pinPlayerAt(c.player(), 1050 + 32);
        c.stepFrame();
        assertTrue(c.isTimedGateOpen(0), "重开后踩板 1 应重新开启门 1");
        assertFalse(c.isTimedGateOpen(1), "门 2 仍关闭");
        assertEquals(1, c.timedGatesOpen());
        assertTrue(c.snapshot().platePressedAtMs() >= 0);
    }

    @Test
    void hurtClearsPlatePressedButGateTimerRunsNaturally() {
        ExploreLevel level = gateArena(100, 360, OPEN_MS,
                List.of(new ExploreLevel.EnemySpawn(EnemyKind.SLIME, 400, GROUND - Slime.HEIGHT, -1)),
                List.of());
        ExploreController c = controller(level);
        waitSpawned(c);
        Enemy e = onlySpawned(c);
        Player p = c.player();

        // 站上板开门
        standOnPlate(c, 100);
        c.stepFrame();
        assertTrue(c.snapshot().plates().get(0).pressed());
        assertTrue(c.isTimedGateOpen(0));

        // 让史莱姆撞上来：扣 1 命回出生点，板状态清零、门按剩余时间自然关闭
        e.x = p.x + 6;
        e.y = p.y + 20;
        e.vy = 0;
        p.invincibleFrames = 0;
        c.stepFrame();
        assertEquals(2, c.lives(), "应扣 1 条命");
        assertFalse(c.isPlatePressed(0), "受伤重生后不应残留踩板状态");
        assertFalse(c.snapshot().plates().get(0).pressed());
        assertTrue(c.isTimedGateOpen(0), "门按剩余时间继续计时（受伤不清计时）");
        assertEquals(60, p.x, 1.0, "应回到出生点 x=60 附近");

        // 回出生点后不再踩板：等剩余 3 秒走完，门自然关闭
        e.x = 1200;
        e.y = GROUND - e.height;
        for (int i = 0; i < 184; i++) {
            c.stepFrame();
        }
        assertFalse(c.isTimedGateOpen(0), "3 秒后门应自然关闭");
        // 再踩板仍可重新开门
        standOnPlate(c, 100);
        c.stepFrame();
        assertTrue(c.isTimedGateOpen(0));
    }

    // ===================== 兼容 / 第 3 关走查 =====================

    @Test
    void levelsWithoutTimedGatesHaveEmptyViewsAndSafeAccessors() {
        for (int n = 1; n <= 2; n++) {
            ExploreController c = new ExploreController(ExploreCatalog.level(n));
            ExploreSnapshot s = c.snapshot();
            assertTrue(s.plates().isEmpty(), "第 " + n + " 关没有压力板");
            assertTrue(s.timedGates().isEmpty(), "第 " + n + " 关没有限时藤门");
            assertEquals(-1.0, s.platePressedAtMs(), 1e-9);
            assertEquals(-1.0, s.timedGateBlockedAtMs(), 1e-9);
            assertFalse(c.isTimedGateOpen(0));
            assertEquals(0, c.timedGatesOpen());
            assertEquals(0.0, c.timedGateRemainMs(0), 1e-9);
            assertFalse(c.isPlatePressed(0));
        }
    }

    @Test
    void levelThreeWalkthroughOpensBothGatesAndClears() {
        ExploreController c = new ExploreController(ExploreCatalog.level(3), -1, null, Weapon.SWORD);
        Player p = c.player();
        p.invincibleFrames = 1_000_000;
        assertEquals(2, c.snapshot().timedGates().size());
        assertEquals(2, c.snapshot().plates().size());

        // 门 1：踩板 1（1050..1114）→ 向右跑过门 1（1210..1258）
        pinPlayerAt(p, 1050 + 32);
        c.stepFrame();
        assertTrue(c.isTimedGateOpen(0), "踩板 1 应开启门 1");
        pinPlayerAt(p, 1210 - Player.WIDTH);
        c.input().setRight(true);
        for (int i = 0; i < 40; i++) {
            c.stepFrame();
        }
        c.input().setRight(false);
        assertTrue(p.x > 1210 + 48, "应穿过门 1，实际 x=" + p.x);

        // 检查点 2（1340）
        pinPlayerAt(p, 1340);
        c.stepFrame();
        assertEquals(1, c.activeCheckpoint(), "检查点 2 应被激活");

        // 检查点 3（2600）；原地等 180 帧（3 秒）让门 1 自然关闭
        pinPlayerAt(p, 2600);
        c.stepFrame();
        assertEquals(2, c.activeCheckpoint(), "检查点 3 应被激活");
        for (int i = 0; i < 180; i++) {
            c.stepFrame();
        }
        assertFalse(c.isTimedGateOpen(0), "3 秒后门 1 应已自动关闭");

        // 门 2：踩板 2（2700..2764）→ 向右跑过门 2（2880..2928）
        pinPlayerAt(p, 2700 + 32);
        c.stepFrame();
        assertTrue(c.isTimedGateOpen(1), "踩板 2 应开启门 2");
        assertFalse(c.isTimedGateOpen(0), "门 2 开启不会影响已关闭的门 1");
        pinPlayerAt(p, 2880 - Player.WIDTH);
        c.input().setRight(true);
        for (int i = 0; i < 40; i++) {
            c.stepFrame();
        }
        c.input().setRight(false);
        assertTrue(p.x > 2880 + 48, "应穿过门 2，实际 x=" + p.x);

        // 终点（3130）
        pinPlayerAt(p, c.level().goalX());
        c.stepFrame();
        assertEquals(GameState.Outcome.CLEARED, c.outcome(), "穿过两道棘门抵达终点应过关");
    }
}
