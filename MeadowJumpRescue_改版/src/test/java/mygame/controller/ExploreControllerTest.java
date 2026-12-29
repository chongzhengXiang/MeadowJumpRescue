package mygame.controller;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.BitSet;
import java.util.List;
import mygame.model.Checkpoint;
import mygame.model.Enemy;
import mygame.model.EnemyKind;
import mygame.model.ExploreCatalog;
import mygame.model.ExploreLevel;
import mygame.model.GameConfig;
import mygame.model.GameState;
import mygame.model.Player;
import mygame.model.Turtle;
import org.junit.jupiter.api.Test;

/**
 * 探索闯关控制器测试：宽世界边界、相机跟随、检查点激活与重生、金币保留、
 * 区段刷怪、踩踏、失败与从检查点重开、终点过关。
 */
class ExploreControllerTest {

    /** 测试用空白宽关卡：无敌人、无平台、无检查点（终点悬在右上角不挡路），便于纯运动测试。 */
    private static ExploreLevel openLevel(int worldWidth) {
        return new ExploreLevel(1, "测试空地", worldWidth, 0,
                60, GameConfig.GROUND_TOP - Player.HEIGHT,
                List.of(), List.of(), List.of(), List.of(), List.of(),
                worldWidth - ExploreLevel.GOAL_WIDTH, 0, 30.0);
    }

    @Test
    void playerClampsToWorldWidthAndCameraReachesRightEdge() {
        ExploreLevel level = openLevel(1600);
        ExploreController c = new ExploreController(level);
        c.input().setRight(true);
        for (int i = 0; i < 1200; i++) {
            c.stepFrame();
        }
        Player p = c.player();
        assertEquals(1600 - p.width, p.x, "玩家应被夹在宽世界右边界内");
        assertEquals(800, c.camX(), "相机应停在最右 camX = worldWidth - 800");
        assertEquals(1600 - p.width, c.snapshot().player().x());
    }

    @Test
    void cameraFollowsDeadZoneWhileWalkingRight() {
        ExploreController c = new ExploreController(openLevel(1600));
        assertEquals(0, c.camX());
        c.input().setRight(true);
        boolean sawMidScroll = false;
        int prevCam = 0;
        for (int i = 0; i < 250; i++) {
            c.stepFrame();
            assertTrue(c.camX() >= prevCam, "相机不应逆向抖动");
            prevCam = c.camX();
            if (c.camX() > 0 && c.camX() < 800) {
                sawMidScroll = true;
            }
        }
        assertTrue(sawMidScroll, "行走过程中相机应平滑滚动经过中间值");
        int center = c.player().x + c.player().width / 2;
        int screenX = center - c.camX();
        assertTrue(screenX >= ExploreController.DEAD_ZONE_LEFT
                && screenX <= ExploreController.DEAD_ZONE_RIGHT + 5, "滚动时玩家应保持在死区边界附近");
    }

    @Test
    void checkpointActivatesOnTouchAndRespawnKeepsCoins() {
        ExploreController c = new ExploreController(ExploreCatalog.level(1));
        Player p = c.player();
        // 直接把玩家放到检查点旗子上：碰触即激活
        p.x = 830;
        p.y = 492;
        p.onGround = true;
        c.stepFrame();
        assertEquals(0, c.activeCheckpoint(), "碰到旗子应立即激活为最近检查点");
        assertTrue(c.snapshot().checkpoints().get(0).active());
        assertEquals(830, c.respawnX());
        assertEquals(492, c.respawnY());
        assertTrue(c.snapshot().checkpointActivatedAtMs() >= 0);

        // 拾取一枚金币（平台上方那颗）
        p.x = 850;
        p.y = 394;
        p.vy = 0;
        c.stepFrame();
        assertEquals(1, c.coinsCollected(), "碰到金币应计数");

        // 躲到安全区等区段敌人入场（区段已在经过时触发）
        p.x = 600;
        p.y = 492;
        p.vy = 0;
        p.onGround = true;
        for (int i = 0; i < 80; i++) {
            c.stepFrame();
        }
        Enemy target = null;
        for (Enemy e : c.enemies()) {
            if (e.spawned) {
                target = e;
                break;
            }
        }
        assertTrue(target != null, "区段敌人应在预警结束后入场");

        // 撞到敌人：扣 1 条命并回到最近检查点；已拾金币保留
        p.invincibleFrames = 0;
        p.x = target.x;
        p.y = target.y;
        p.vy = 0;
        p.prevY = p.y;
        c.stepFrame();
        assertEquals(2, c.lives());
        assertEquals(c.respawnX(), p.x, "受伤后应回到最近检查点 x");
        assertEquals(c.respawnY(), p.y, "受伤后应回到最近检查点 y");
        assertTrue(p.isInvincible(), "重生后应带短暂无敌");
        assertEquals(1, c.coinsCollected(), "重生后已拾金币应保留");
    }

    @Test
    void threeHitsFailTheRunAndRestartHonorsCheckpoint() {
        ExploreLevel level = ExploreCatalog.level(1);
        ExploreController c = new ExploreController(level);
        Player p = c.player();
        // 先激活检查点
        p.x = 830;
        p.y = 492;
        c.stepFrame();
        assertEquals(0, c.activeCheckpoint());

        // 在安全区等敌人入场
        p.x = 600;
        p.y = 492;
        for (int i = 0; i < 80; i++) {
            c.stepFrame();
        }
        Enemy target = c.enemies().stream().filter(e -> e.spawned).findFirst().orElseThrow();
        for (int hit = 0; hit < 3; hit++) {
            p.invincibleFrames = 0;
            p.x = target.x;
            p.y = target.y;
            p.vy = 0;
            p.prevY = p.y;
            c.stepFrame();
            if (hit < 2) {
                assertEquals(2 - hit, c.lives());
                assertEquals(GameState.Outcome.NONE, c.outcome());
            }
        }
        assertEquals(0, c.lives());
        assertEquals(GameState.Outcome.FAILED, c.outcome());

        // 失败后从最近检查点重开：检查点已激活、玩家在检查点、已过区段不再刷怪
        ExploreController retry = new ExploreController(level, 0);
        assertEquals(0, retry.activeCheckpoint());
        assertEquals(retry.respawnX(), retry.player().x);
        assertEquals(retry.respawnY(), retry.player().y);
        assertTrue(retry.snapshot().checkpoints().get(0).active());
        for (int i = 0; i < 10; i++) {
            retry.stepFrame();
        }
        assertTrue(retry.enemies().isEmpty(), "重开时已通过区段不应重新刷怪");
        assertEquals(GameState.Outcome.NONE, retry.outcome());
        retry.stop();
    }

    @Test
    void stompingEnemyCountsAndBouncesPlayer() {
        ExploreController c = new ExploreController(ExploreCatalog.level(1));
        // 等第 0 区段的乌龟入场
        for (int i = 0; i < 45; i++) {
            c.stepFrame();
        }
        Enemy turtle = null;
        for (Enemy e : c.enemies()) {
            if (e.spawned && e.kind == EnemyKind.TURTLE) {
                turtle = e;
                break;
            }
        }
        assertTrue(turtle != null, "第 0 区段乌龟应已入场");
        Player p = c.player();
        p.x = turtle.x;
        p.y = turtle.y - p.height - 2;
        p.prevY = p.y;
        p.vy = 6;
        p.onGround = false;
        c.stepFrame();
        assertEquals(1, c.stomps(), "从上方落下踩中应计一次踩踏");
        assertEquals(GameConfig.STOMP_BOUNCE, p.vy, "踩中后应向上弹起");
        assertTrue(turtle.isShell(), "乌龟被踩后应缩壳");
        assertFalse(turtle.canBeStomped(), "缩壳乌龟不可再踩");
        assertEquals(3, c.lives(), "踩踏不应扣血");
    }

    @Test
    void touchingGoalClearsLevel() {
        ExploreLevel level = ExploreCatalog.level(1);
        ExploreController c = new ExploreController(level);
        Player p = c.player();
        p.x = level.goalX() + 4;
        p.y = level.goalY() + 20;
        c.stepFrame();
        assertEquals(GameState.Outcome.CLEARED, c.outcome());
        assertEquals(GameState.Outcome.CLEARED, c.snapshot().outcome());
    }

    @Test
    void coinIsCollectedOnceAndDisappears() {
        ExploreLevel level = new ExploreLevel(1, "金币测试", 1600, 0,
                60, GameConfig.GROUND_TOP - Player.HEIGHT,
                List.of(), List.of(), List.of(),
                List.of(new ExploreLevel.CoinSpot(300, 504)), List.of(),
                1500, GameConfig.GROUND_TOP - ExploreLevel.GOAL_HEIGHT, 30.0);
        ExploreController c = new ExploreController(level);
        Player p = c.player();
        p.x = 300;
        p.y = 480;
        p.vy = 0;
        c.stepFrame();
        assertEquals(1, c.coinsCollected());
        assertTrue(c.snapshot().coins().isEmpty());
        // 离开再回来也不会重复计数
        p.x = 60;
        c.stepFrame();
        p.x = 300;
        c.stepFrame();
        assertEquals(1, c.coinsCollected());
    }

    @Test
    void sectionsSpawnOnlyOnceWhenPlayerEntersThem() {
        ExploreController c = new ExploreController(ExploreCatalog.level(1));
        c.stepFrame();
        int afterStart = c.enemies().size();
        assertEquals(1, afterStart, "出生后应只刷出第 0 区段的 1 只乌龟");
        // 停留若干帧不应重复刷怪
        for (int i = 0; i < 10; i++) {
            c.stepFrame();
        }
        assertEquals(1, c.enemies().size());
        // 进入第二区段（x ≥ 700）后追加该区段 2 只
        Player p = c.player();
        p.x = 720;
        p.y = 492;
        c.stepFrame();
        assertEquals(3, c.enemies().size());
        // 回到左侧不会再次触发
        p.x = 60;
        c.stepFrame();
        assertEquals(3, c.enemies().size());
    }

    @Test
    void enemyWorldWidthDefaultsTo800AndFollowsConfiguredWidth() {
        // 默认 800：向右走的乌龟在 x = 800 - 40 = 760 处掉头
        Turtle narrow = new Turtle(700, GameConfig.GROUND_TOP - Turtle.HEIGHT, 1);
        narrow.setSpeedScale(3.0);
        narrow.spawned = true;
        for (int i = 0; i < 200; i++) {
            narrow.update(1.0);
        }
        assertTrue(narrow.x <= 800 - Turtle.WIDTH, "默认世界宽 800：敌人不应越界");
        assertEquals(GameConfig.WORLD_WIDTH, narrow.worldWidth());
        // 探索宽世界：同样的乌龟可以走到 1600 才掉头
        Turtle wide = new Turtle(700, GameConfig.GROUND_TOP - Turtle.HEIGHT, 1);
        wide.setWorldWidth(1600);
        wide.setSpeedScale(3.0);
        wide.spawned = true;
        for (int i = 0; i < 400; i++) {
            wide.update(1.0);
        }
        assertTrue(wide.x > 800, "宽世界下敌人应能越过 800 继续向右");
        assertTrue(wide.x <= 1600 - Turtle.WIDTH, "宽世界下敌人不应越过 1600");
        assertEquals(1600, wide.worldWidth());
        // 非正宽度回落到默认 800
        wide.setWorldWidth(0);
        assertEquals(GameConfig.WORLD_WIDTH, wide.worldWidth());
    }

    // ===================== 小地图迷雾（B 阶段） =====================

    @Test
    void fogStartsWithSpawnRoomLitAndReachesFullWhenWalkingAcross() {
        ExploreController c = new ExploreController(ExploreCatalog.level(1));
        ExploreSnapshot.FogView start = c.snapshot().fog();
        assertEquals(10, start.cols());
        assertEquals(4, start.rows());
        assertEquals(40, start.totalCells());
        assertEquals(16, start.exploredCount(), "开局只点亮出生房间（房 1：列 0–3 × 4 行）");
        assertEquals(40, start.percent());
        assertTrue(start.isExplored(0, 0));
        assertTrue(start.isExplored(3, 3));
        assertFalse(start.isExplored(4, 0), "房 2 尚未进入");
        assertFalse(start.isExplored(9, 3));
        assertEquals(-1, c.snapshot().revealedRoom(), "构造期点亮不触发闪边");
        assertEquals(-1, c.snapshot().roomRevealedAtMs());

        grabKeyThenWalkRightFromStart(c);
        ExploreSnapshot.FogView end = c.snapshot().fog();
        assertEquals(40, end.exploredCount(), "走进全部房间后应点亮整张图");
        assertEquals(100, end.percent());
        assertTrue(end.isExplored(9, 3));
        assertEquals(2, c.snapshot().revealedRoom(), "最后新点亮的是房 3");
        assertEquals(40, c.explored().cardinality());
    }

    @Test
    void persistedFogIsRestoredOnRestartAndOnlyGrows() {
        ExploreLevel level = ExploreCatalog.level(1);
        ExploreController first = new ExploreController(level);
        grabKeyThenWalkRightFromStart(first);
        BitSet saved = first.explored();
        assertEquals(40, saved.cardinality());

        // 重开同一关（带存档迷雾）：从出生点开始，但已探索房间保留
        ExploreController second = new ExploreController(level, -1, saved);
        ExploreSnapshot.FogView f = second.snapshot().fog();
        assertEquals(0, second.camX(), "重开相机回到起点");
        assertEquals(40, f.exploredCount());
        assertEquals(100, f.percent());
        assertTrue(f.isExplored(9, 0), "旧存档里探索过的房间格应保留");
        // 控制器取的是副本：外部改 saved 不影响本局
        saved.clear();
        assertEquals(40, second.snapshot().fog().exploredCount());

        // 带部分迷雾重开（旧档只在房 3 亮一格）：房 3 整块补齐 + 出生房 1 点亮，只增不减
        BitSet partial = new BitSet();
        partial.set(ExploreFogIndex(9, 1, 10));
        ExploreController third = new ExploreController(level, -1, partial);
        ExploreSnapshot.FogView pf = third.snapshot().fog();
        assertTrue(pf.isExplored(9, 1), "旧存档的远格保留");
        assertTrue(pf.isExplored(8, 0), "旧档沾到一格的房 3 应整块补齐");
        assertTrue(pf.isExplored(0, 0), "出生房间照常点亮");
        assertFalse(pf.isExplored(4, 0), "没沾到的房 2 不扩散");
        assertEquals(24, pf.exploredCount(), "房 3 补齐 8 格 + 出生房 1 的 16 格 = 24");
        assertEquals(60, pf.percent());
        assertEquals(-1, third.snapshot().revealedRoom(), "旧档补齐不触发闪边");
        assertEquals(-1, third.snapshot().roomRevealedAtMs());
        // 超出格网的位会被裁掉
        BitSet dirty = new BitSet();
        dirty.set(0, 200);
        ExploreController fourth = new ExploreController(level, -1, dirty);
        assertEquals(40, fourth.snapshot().fog().exploredCount());
    }

    @Test
    void revealedRoomIsRecordedWhenEnteringNewRoom() {
        ExploreController c = new ExploreController(ExploreCatalog.level(1));
        Player p = c.player();
        assertEquals(-1, c.snapshot().revealedRoom());
        assertEquals(-1, c.snapshot().roomRevealedAtMs());

        // 走进房 2 [640,1280)：整块点亮到 80%，记录新点亮房间与时刻
        p.x = 640;
        p.y = 492;
        p.vy = 0;
        p.onGround = true;
        c.stepFrame();
        ExploreSnapshot s2 = c.snapshot();
        assertEquals(1, s2.revealedRoom(), "新点亮房 2 的下标为 1");
        assertEquals(c.elapsedMs(), s2.roomRevealedAtMs(), "应记录点亮时刻");
        assertEquals(32, s2.fog().exploredCount());
        assertEquals(80, s2.fog().percent());
        assertTrue(s2.fog().isExplored(4, 0));
        assertTrue(s2.fog().isExplored(7, 3));
        assertFalse(s2.fog().isExplored(8, 0));

        // 在房 2 内继续走：不刷新新点亮事件
        double firstRevealAt = s2.roomRevealedAtMs();
        for (int i = 0; i < 5; i++) {
            c.stepFrame();
        }
        assertEquals(1, c.snapshot().revealedRoom());
        assertEquals(firstRevealAt, c.snapshot().roomRevealedAtMs(), "已亮房间不重复记录事件");

        // 走进房 3 [1280,1600)：100%，事件更新
        p.x = 1280;
        p.y = 492;
        p.onGround = true;
        p.vy = 0;
        c.stepFrame();
        ExploreSnapshot s3 = c.snapshot();
        assertEquals(2, s3.revealedRoom());
        assertTrue(s3.roomRevealedAtMs() > firstRevealAt);
        assertEquals(40, s3.fog().exploredCount());
        assertEquals(100, s3.fog().percent());
        assertTrue(s3.fog().isExplored(9, 3));
    }

    @Test
    void restartFromCheckpointLightsItsRoomOnly() {
        ExploreController c = new ExploreController(ExploreCatalog.level(1), 0);
        ExploreSnapshot.FogView f = c.snapshot().fog();
        assertEquals(16, f.exploredCount(), "从检查点 830 重开只点亮房 2（16 格）");
        assertEquals(40, f.percent());
        assertTrue(f.isExplored(4, 0));
        assertTrue(f.isExplored(7, 3));
        assertFalse(f.isExplored(0, 0), "房 1 未点亮");
        assertFalse(f.isExplored(8, 0), "房 3 未点亮");
        assertEquals(-1, c.snapshot().revealedRoom(), "重开构造期点亮不触发闪边");
    }

    /** 测试辅助：拾取第 1 关高台上的钥匙（打开闸门）并让玩家无敌，再从出生点一路向右走完。 */
    private static void grabKeyThenWalkRightFromStart(ExploreController c) {
        ExploreLevel level = c.level();
        ExploreLevel.KeySpot key = level.keys().get(0);
        Player p = c.player();
        p.x = key.x();
        p.y = key.y();
        p.vy = 0;
        c.stepFrame();
        assertTrue(c.isKeyTaken(0), "高台上的钥匙应可拾取");
        assertTrue(c.isGateOpen(0), "拾取钥匙后对应闸门应开启");
        p.x = level.spawnX();
        p.y = level.spawnY();
        p.onGround = true;
        p.vy = 0;
        p.invincibleFrames = 100_000;
        c.input().setRight(true);
        for (int i = 0; i < 1200; i++) {
            c.stepFrame();
        }
    }

    // ===================== 轻量探索元素（A 阶段） =====================

    @Test
    void pearlsAreOptionalAndCountedOnce() {
        ExploreLevel level = ExploreCatalog.level(1);
        ExploreController c = new ExploreController(level);
        assertEquals(3, c.snapshot().pearlsTotal());
        assertEquals(0, c.pearlsCollected());
        Player p = c.player();
        for (int i = 0; i < level.pearls().size(); i++) {
            ExploreLevel.CoinSpot ps = level.pearls().get(i);
            p.x = ps.x();
            p.y = ps.y();
            p.vy = 0;
            c.stepFrame();
            assertEquals(i + 1, c.pearlsCollected(), "碰到晶石应计数");
            assertTrue(c.snapshot().pearls().get(i).collected());
        }
        // 离开再回来不会重复计数
        ExploreLevel.CoinSpot first = level.pearls().get(0);
        p.x = first.x();
        p.y = first.y();
        p.vy = 0;
        c.stepFrame();
        assertEquals(3, c.pearlsCollected());
        long collectedViews = c.snapshot().pearls().stream()
                .filter(ExploreSnapshot.PearlView::collected).count();
        assertEquals(3, collectedViews);
    }

    @Test
    void lockedGateBlocksPlayerUntilKeyIsCollected() {
        ExploreLevel level = ExploreCatalog.level(1);
        ExploreController c = new ExploreController(level);
        ExploreLevel.KeyGate gate = level.gates().get(0);
        Player p = c.player();
        p.invincibleFrames = 100_000;
        p.x = 1100;
        p.y = GameConfig.GROUND_TOP - Player.HEIGHT;
        p.onGround = true;
        c.input().setRight(true);
        for (int i = 0; i < 200; i++) {
            c.stepFrame();
        }
        assertEquals(gate.x() - p.width, p.x, "未持钥匙时闸门应把玩家横向挡在左侧");
        assertTrue(c.snapshot().gates().get(0).locked());
        assertTrue(c.snapshot().gateBlockedAtMs() >= 0, "撞上闸门应记录提示时刻");

        // 到高台拾取钥匙：对应闸门立即开启
        ExploreLevel.KeySpot key = level.keys().get(0);
        p.x = key.x();
        p.y = key.y();
        p.vy = 0;
        c.stepFrame();
        assertTrue(c.isKeyTaken(0));
        assertTrue(c.isGateOpen(0));
        assertFalse(c.snapshot().gates().get(0).locked());
        assertTrue(c.snapshot().keyTakenAtMs() >= 0);

        // 回到门前继续向右：这次能穿过原闸门位置
        p.x = 1100;
        p.y = GameConfig.GROUND_TOP - Player.HEIGHT;
        p.onGround = true;
        p.vy = 0;
        for (int i = 0; i < 240 && p.x < gate.x() + gate.width() + 120; i++) {
            c.stepFrame();
        }
        assertTrue(p.x > gate.x() + gate.width(), "持钥匙后应能通过闸门");
    }

    @Test
    void checkpointRestartBeyondGateTreatsItAsOpen() {
        ExploreLevel level = new ExploreLevel(1, "闸门重开测试", 1600, 0,
                60, GameConfig.GROUND_TOP - Player.HEIGHT,
                List.of(),
                List.of(new Checkpoint(300, GameConfig.GROUND_TOP - Checkpoint.DEFAULT_HEIGHT)),
                List.of(), List.of(), List.of(),
                1500, 0, 30.0,
                List.of(new ExploreLevel.KeySpot(100, GameConfig.GROUND_TOP - ExploreLevel.KEY_HEIGHT)),
                List.of(new ExploreLevel.KeyGate(200, 300, 40, 240)));
        ExploreController retry = new ExploreController(level, 0);
        assertTrue(retry.isKeyTaken(0), "检查点在闸门右侧时重开应视为已开门");
        assertTrue(retry.isGateOpen(0));
        assertFalse(retry.snapshot().gates().get(0).locked());
    }

    @Test
    void pausedControllerFreezesPhysicsAndTimerUntilResumed() {
        ExploreController c = new ExploreController(ExploreCatalog.level(1));
        Player p = c.player();
        c.input().setRight(true);
        c.setPaused(true);
        double t0 = c.elapsedMs();
        int x0 = p.x;
        for (int i = 0; i < 120; i++) {
            c.stepFrame();
        }
        assertEquals(t0, c.elapsedMs(), "暂停期间计时不走");
        assertEquals(x0, p.x, "暂停期间玩家不移动");
        assertTrue(c.isPaused());
        c.setPaused(false);
        for (int i = 0; i < 10; i++) {
            c.stepFrame();
        }
        assertTrue(p.x > x0, "恢复后应继续移动");
        assertTrue(c.elapsedMs() > t0);
    }

    private static int ExploreFogIndex(int col, int row, int cols) {
        return row * cols + col;
    }

    @Test
    void hurtAndRespawnKeepFogUntouched() {
        // 专用关卡：出生点 60、检查点 200、一只从 600 向左走的乌龟，终点悬在右上角不挡路；
        // 房间块按 640/640/320 划分（与第 1 关一致），便于验证迷雾不回退
        ExploreLevel level = new ExploreLevel(1, "迷雾重生测试", 1600, 0,
                60, GameConfig.GROUND_TOP - Player.HEIGHT,
                List.of(),
                List.of(new Checkpoint(200, GameConfig.GROUND_TOP - Checkpoint.DEFAULT_HEIGHT)),
                List.of(new ExploreLevel.Section(0, List.of(
                        new ExploreLevel.EnemySpawn(EnemyKind.TURTLE, 600, GameConfig.GROUND_TOP - Turtle.HEIGHT, -1)))),
                List.of(), List.of(),
                1500, 0, 30.0, List.of(), List.of(),
                List.of(new ExploreLevel.Room(0, 640, "a"),
                        new ExploreLevel.Room(640, 640, "b"),
                        new ExploreLevel.Room(1280, 320, "c")));
        ExploreController c = new ExploreController(level);
        Player p = c.player();
        ExploreSnapshot.FogView start = c.snapshot().fog();
        assertEquals(16, start.exploredCount(), "开局点亮出生房间（房 1）16 格");
        assertEquals(40, start.percent());

        // 等乌龟预警结束入场，再走到检查点激活它
        for (int i = 0; i < 80; i++) {
            c.stepFrame();
        }
        Enemy target = c.enemies().stream().filter(e -> e.spawned).findFirst().orElseThrow();
        p.x = 200;
        p.y = GameConfig.GROUND_TOP - Player.HEIGHT;
        c.stepFrame();
        assertEquals(0, c.activeCheckpoint(), "检查点应已激活");
        int fogBefore = c.snapshot().fog().exploredCount();
        assertEquals(16, fogBefore, "仍在房 1 内，迷雾不变");

        // 强制撞一次乌龟：扣 1 条命并从检查点重生，迷雾格数保持不变
        p.invincibleFrames = 0;
        p.x = target.x;
        p.y = target.y;
        p.vy = 0;
        p.prevY = p.y;
        c.stepFrame();
        assertEquals(2, c.lives());
        assertEquals(c.respawnX(), p.x, "应回到最近检查点");
        assertEquals(fogBefore, c.snapshot().fog().exploredCount(), "重生不应清空或减少已探索迷雾");
        assertTrue(c.snapshot().fog().isExplored(0, 0));
        assertFalse(c.snapshot().fog().isExplored(4, 0), "房 2 仍未点亮");
        assertFalse(c.snapshot().fog().isExplored(9, 0));
    }
}
