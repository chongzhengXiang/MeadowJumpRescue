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
import mygame.model.Turtle;
import mygame.model.Weapon;
import org.junit.jupiter.api.Test;

/**
 * 探索闯关 C2 可破坏藤蔓墙测试（控制器级）：三武器阻挡、短刃两击破墙（同挥击只扣一次）、
 * 顿帧、长枪远打 / 同帧命中敌人与墙、短弓箭撞墙消失并按 3 击破厚墙、受伤/检查点重开保留破坏状态、
 * 已激活检查点反复补箭、第 2 关缩略通关走查。
 */
class ExploreBreakWallTest {

    private static final int GROUND = GameConfig.GROUND_TOP;

    // ===================== 工具 =====================

    /** 1600 宽试验场：一面藤蔓墙 + 可选敌人 / 检查点。 */
    private static ExploreLevel wallArena(int wallX, int wallHp,
                                          List<ExploreLevel.EnemySpawn> spawns,
                                          List<Checkpoint> checkpoints) {
        return new ExploreLevel(1, "藤墙试验场", 1600, 0,
                60, GROUND - Player.HEIGHT,
                List.of(), checkpoints,
                spawns.isEmpty() ? List.of() : List.of(new ExploreLevel.Section(0, spawns)),
                List.of(), List.of(),
                1560, GROUND - ExploreLevel.GOAL_HEIGHT, 30.0,
                List.of(), List.of(),
                List.of(new ExploreLevel.Room(0, 1600, "全程")),
                List.of(new ExploreLevel.BreakWall(wallX, 240, 48, 300, wallHp)));
    }

    private static ExploreController controller(ExploreLevel level, Weapon weapon) {
        return new ExploreController(level, -1, null, weapon);
    }

    /** 把玩家钉在墙前地面上（朝向默认向右）。 */
    private static void pinPlayerAtWall(Player p, int wallX) {
        p.x = wallX - Player.WIDTH;
        p.y = GROUND - Player.HEIGHT;
        p.onGround = true;
        p.vy = 0;
    }

    private static void pinPlayerAt(Player p, int x) {
        p.x = x;
        p.y = GROUND - Player.HEIGHT;
        p.onGround = true;
        p.vy = 0;
    }

    /** 按一次攻击键（只产生一次按下沿，随后松开）。 */
    private static void pressAttack(ExploreController c) {
        c.input().setAttack(true);
        c.stepFrame();
        c.input().setAttack(false);
    }

    private static void waitSpawned(ExploreController c) {
        for (int i = 0; i < 45; i++) {
            c.stepFrame();
        }
    }

    private static Enemy onlySpawned(ExploreController c) {
        return c.enemies().stream().filter(e -> e.spawned).findFirst().orElseThrow();
    }

    /** 短刃贴墙连砍 swings 刀，逐刀断言只命中墙一次，最后墙破开。 */
    private static void breakWallWithSword(ExploreController c, int wallIndex, int swings) {
        ExploreLevel.BreakWall w = c.level().walls().get(wallIndex);
        for (int s = 0; s < swings; s++) {
            while (c.isAttacking()) {
                c.stepFrame();
            }
            pinPlayerAtWall(c.player(), w.x());
            int hitsBefore = c.wallHits();
            pressAttack(c);
            int guard = 0;
            while (c.wallHits() == hitsBefore && guard++ < 25) {
                c.stepFrame();
            }
            assertEquals(hitsBefore + 1, c.wallHits(), "第 " + (s + 1) + " 刀应命中墙一次");
        }
        assertEquals(0, c.wallHp(wallIndex), "墙应在 " + swings + " 刀后破开");
        assertTrue(c.isWallBroken(wallIndex));
        // 走完破墙命中当帧的顿帧与剩余收招，避免后续 stepFrame 落在顿帧早退分支
        int settle = 0;
        while (c.isAttacking() && settle++ < 60) {
            c.stepFrame();
        }
    }

    // ===================== 阻挡 =====================

    @Test
    void allWeaponsAreBlockedByIntactWall() {
        for (Weapon w : Weapon.values()) {
            ExploreController c = controller(wallArena(300, 2, List.of(), List.of()), w);
            Player p = c.player();
            c.input().setRight(true);
            for (int i = 0; i < 120; i++) {
                c.stepFrame();
            }
            assertTrue(p.x <= 300 - Player.WIDTH + 1e-6,
                    w + " 应被藤蔓墙挡住，实际 x=" + p.x);
            ExploreSnapshot s = c.snapshot();
            assertEquals(1, s.wallsTotal());
            assertEquals(1, s.walls().size());
            assertEquals(300, s.walls().get(0).x());
            assertEquals(240, s.walls().get(0).y());
            assertEquals(48, s.walls().get(0).width());
            assertEquals(300, s.walls().get(0).height());
            assertEquals(2, s.walls().get(0).hp());
            assertEquals(2, s.walls().get(0).maxHp());
            assertTrue(s.wallBlockedAtMs() >= 0, w + " 撞墙时刻应被记录");
            assertEquals(0, s.wallsBroken());
            assertEquals(0, s.wallHits());
            assertEquals(-1, s.wallHitAtMs(), 1e-9);
            assertEquals(-1, s.wallBrokenAtMs(), 1e-9);
        }
    }

    @Test
    void levelOneHasNoWalls() {
        ExploreController c = new ExploreController(ExploreCatalog.level(1));
        assertEquals(0, c.snapshot().wallsTotal());
        assertTrue(c.snapshot().walls().isEmpty());
        assertEquals(0, c.wallsBroken());
        assertEquals(0, c.wallHits());
        assertFalse(c.isWallBroken(0), "越界返回 false");
        assertEquals(0, c.wallHp(0), "越界返回 0");
    }

    // ===================== 短刃破墙 =====================

    @Test
    void swordBreaksWallInTwoSwingsOneHitPerSwing() {
        ExploreController c = controller(wallArena(300, 2, List.of(), List.of()), Weapon.SWORD);
        Player p = c.player();
        pinPlayerAtWall(p, 300);
        pressAttack(c);
        int guard = 0;
        while (c.wallHits() == 0 && guard++ < 20) {
            p.x = 300 - Player.WIDTH;
            c.stepFrame();
        }
        assertEquals(1, c.wallHits(), "第一刀命中墙一次");
        assertEquals(1, c.wallHp(0));
        assertFalse(c.isWallBroken(0));
        assertEquals(1, c.snapshot().wallHits());
        assertTrue(c.snapshot().wallHitAtMs() >= 0);
        assertEquals(1, c.hitFx().size(), "命中墙应生成星爆");
        assertEquals(1, c.snapshot().walls().size());
        assertEquals(1, c.snapshot().walls().get(0).hp(), "快照应反映扣血后的剩余 hp");
        assertEquals(2, c.snapshot().walls().get(0).maxHp());

        // 收招走完整套动作：同一次挥击命中窗口多帧，但每面墙只扣 1 hp
        int steps = 0;
        while (c.isAttacking() && steps++ < 40) {
            pinPlayerAtWall(p, 300);
            c.stepFrame();
        }
        assertEquals(1, c.wallHits(), "同一次挥击只应扣 1 hp");
        assertEquals(1, c.wallHp(0));

        // 第二刀破墙
        pinPlayerAtWall(p, 300);
        pressAttack(c);
        guard = 0;
        while (c.wallHits() == 1 && guard++ < 20) {
            pinPlayerAtWall(p, 300);
            c.stepFrame();
        }
        assertEquals(2, c.wallHits());
        assertTrue(c.isWallBroken(0), "第二刀应破开藤蔓墙");
        assertEquals(1, c.wallsBroken());
        assertEquals(0, c.wallHp(0));
        assertTrue(c.snapshot().walls().isEmpty(), "破开的墙不再出现在快照里");
        assertEquals(1, c.snapshot().wallsBroken());
        assertEquals(1, c.snapshot().wallsTotal());
        assertTrue(c.snapshot().wallBrokenAtMs() >= 0, "破墙时刻应被记录");

        // 破墙后可以穿过原墙位置
        int s2 = 0;
        while (c.isAttacking() && s2++ < 40) {
            c.stepFrame();
        }
        c.input().setRight(true);
        for (int i = 0; i < 40; i++) {
            c.stepFrame();
        }
        c.input().setRight(false);
        assertTrue(p.x > 348, "破墙后应能穿过原墙位置，实际 x=" + p.x);
        assertTrue(c.snapshot().wallBlockedAtMs() >= 0, "撞墙记录此前已发生");
    }

    @Test
    void wallHitFreezesLogicForThreeFramesLikeEnemyHit() {
        ExploreController c = controller(wallArena(300, 2, List.of(), List.of()), Weapon.SWORD);
        Player p = c.player();
        pinPlayerAtWall(p, 300);
        pressAttack(c);
        int guard = 0;
        while (c.wallHits() == 0 && guard++ < 20) {
            pinPlayerAtWall(p, 300);
            c.stepFrame();
        }
        assertEquals(1, c.wallHits());
        assertTrue(c.snapshot().shakeFrames() > 0, "命中墙应震屏");
        long frozenFrame = c.framesStepped();
        double frozenMs = c.elapsedMs();
        for (int i = 0; i < 3; i++) {
            c.stepFrame();
            assertEquals(frozenFrame, c.framesStepped(), "近战命中墙顿帧 3 帧：帧号不应前进");
            assertEquals(frozenMs, c.elapsedMs(), 1e-9, "顿帧期间用时不应前进");
        }
        c.stepFrame();
        assertEquals(frozenFrame + 1, c.framesStepped(), "顿帧结束后应恢复推进");
    }

    // ===================== 长枪 =====================

    @Test
    void spearReachesWallFromDistance() {
        ExploreController c = controller(wallArena(420, 2, List.of(), List.of()), Weapon.SPEAR);
        Player p = c.player();
        pinPlayerAt(p, 320);
        pressAttack(c);
        int guard = 0;
        while (c.wallHits() == 0 && guard++ < 25) {
            c.stepFrame();
        }
        assertEquals(1, c.wallHits(), "长枪 84px 枪尖应够到 100px 外的藤蔓墙");
        assertEquals(1, c.wallHp(0));
        assertTrue(p.x + Player.WIDTH < 420, "玩家并未贴身，实际 x=" + p.x);
    }

    @Test
    void spearCanHitEnemyAndWallInSameThrust() {
        ExploreLevel level = wallArena(420, 2,
                List.of(new ExploreLevel.EnemySpawn(EnemyKind.SLIME, 360, GROUND - Slime.HEIGHT, 1)),
                List.of());
        ExploreController c = controller(level, Weapon.SPEAR);
        waitSpawned(c);
        Enemy e = onlySpawned(c);
        Player p = c.player();
        pinPlayerAt(p, 320);
        pressAttack(c);
        int guard = 0;
        while ((c.wallHits() == 0 || c.weaponKills() == 0) && guard++ < 25) {
            e.x = 380;
            e.y = GROUND - e.height;
            e.vy = 0;
            c.stepFrame();
        }
        assertEquals(1, c.wallHits(), "同一枪应命中藤蔓墙一次");
        assertEquals(1, c.wallHp(0));
        assertEquals(1, c.weaponKills(), "同一枪应贯穿命中史莱姆一次");
        assertFalse(e.alive, "史莱姆被长枪命中应死亡");
    }

    // ===================== 短弓 =====================

    @Test
    void bowArrowDamagesWallAndDisappearsUntilBroken() {
        ExploreController c = controller(wallArena(420, 3, List.of(), List.of()), Weapon.BOW);
        Player p = c.player();
        pinPlayerAt(p, 150);
        pressAttack(c);
        int guard = 0;
        while (c.wallHits() == 0 && guard++ < 80) {
            c.stepFrame();
        }
        assertEquals(1, c.wallHits(), "箭矢应命中藤蔓墙");
        assertEquals(2, c.wallHp(0));
        assertFalse(c.isWallBroken(0));
        assertTrue(c.arrows().isEmpty(), "撞墙的箭矢应消失");
        assertTrue(c.snapshot().shakeFrames() > 0, "箭命中墙应轻微震屏");

        // 再补两箭：3 击墙共需 3 支箭
        for (int shot = 2; shot <= 3; shot++) {
            int idle = 0;
            while (c.isAttacking() && idle++ < 60) {
                c.stepFrame();
            }
            pinPlayerAt(p, 150);
            pressAttack(c);
            int g = 0;
            while (c.wallHits() < shot && g++ < 80) {
                c.stepFrame();
            }
            assertEquals(shot, c.wallHits(), "第 " + shot + " 支箭应命中墙");
            if (shot == 2) {
                assertEquals(1, c.wallHp(0), "第三击之前仍差 1 击");
                assertFalse(c.isWallBroken(0));
            }
        }
        assertTrue(c.isWallBroken(0), "3 击墙需 3 支箭才破开");
        assertEquals(1, c.wallsBroken());
        assertEquals(0, c.wallHp(0));
        assertTrue(c.snapshot().walls().isEmpty());
        assertEquals(9, c.ammo(), "短弓共射出 3 支箭");
    }

    @Test
    void brokenWallNoLongerBlocksArrows() {
        // 墙 1 击即破：第一支箭打掉墙，第二支箭可穿过原墙位置打到后面的史莱姆
        ExploreLevel level = wallArena(420, 1,
                List.of(new ExploreLevel.EnemySpawn(EnemyKind.SLIME, 560, GROUND - Slime.HEIGHT, 1)),
                List.of());
        ExploreController c = controller(level, Weapon.BOW);
        waitSpawned(c);
        Enemy e = onlySpawned(c);
        Player p = c.player();
        pinPlayerAt(p, 150);
        pressAttack(c);
        int guard = 0;
        while (c.wallHits() == 0 && guard++ < 80) {
            c.stepFrame();
        }
        assertTrue(c.isWallBroken(0));
        int idle = 0;
        while (c.isAttacking() && idle++ < 60) {
            c.stepFrame();
        }
        pinPlayerAt(p, 150);
        pressAttack(c);
        guard = 0;
        while (c.weaponKills() == 0 && guard++ < 100) {
            if (e.alive) {
                e.x = 560;
                e.y = GROUND - e.height;
                e.vy = 0;
            }
            c.stepFrame();
        }
        assertEquals(1, c.weaponKills(), "破墙之后箭矢应能穿过原墙位置命中敌人");
        assertEquals(1, c.wallHits(), "已破的墙不再挡箭");
    }

    // ===================== 状态保持 / 检查点 =====================

    @Test
    void wallDamagePersistsAcrossHurtAndBrokenWallStaysBroken() {
        ExploreLevel level = wallArena(300, 3,
                List.of(new ExploreLevel.EnemySpawn(EnemyKind.TURTLE, 1200, GROUND - Turtle.HEIGHT, 1)),
                List.of());
        ExploreController c = controller(level, Weapon.SWORD);
        waitSpawned(c);
        Enemy e = onlySpawned(c);
        Player p = c.player();
        e.x = 1400;
        e.y = GROUND - e.height;

        // 先砍一刀：hp 3 → 2
        pinPlayerAtWall(p, 300);
        pressAttack(c);
        int guard = 0;
        while (c.wallHits() == 0 && guard++ < 20) {
            pinPlayerAtWall(p, 300);
            c.stepFrame();
        }
        assertEquals(2, c.wallHp(0));

        // 走完命中当帧的顿帧与收招，再让乌龟撞上来
        int settle = 0;
        while (c.isAttacking() && settle++ < 40) {
            c.stepFrame();
        }
        // 受伤：扣 1 命回出生点；墙的损伤不恢复
        pinPlayerAtWall(p, 300);
        e.x = p.x + 6;
        e.y = p.y + 20;
        e.vy = 0;
        p.invincibleFrames = 0;
        c.stepFrame();
        assertEquals(2, c.lives(), "应扣 1 条命");
        assertEquals(2, c.wallHp(0), "受伤不应修复藤蔓墙的损伤");
        assertFalse(c.isWallBroken(0));

        // 再砍两刀破墙
        e.x = 1400;
        e.y = GROUND - e.height;
        breakWallRemaining(c, 300);
        assertTrue(c.isWallBroken(0));
        assertEquals(1, c.wallsBroken());
        int settle2 = 0;
        while (c.isAttacking() && settle2++ < 40) {
            c.stepFrame();
        }

        // 再次受伤：已破的墙保持破开
        pinPlayerAtWall(p, 300);
        e.x = p.x + 6;
        e.y = p.y + 20;
        e.vy = 0;
        p.invincibleFrames = 0;
        c.stepFrame();
        assertEquals(1, c.lives(), "应再扣 1 条命");
        assertTrue(c.isWallBroken(0), "已破的墙在受伤后仍保持破开");
        assertTrue(c.snapshot().walls().isEmpty());
    }

    /** 在已有一刀的情况下继续贴墙砍到破（每刀等收招完、命中一次）。 */
    private static void breakWallRemaining(ExploreController c, int wallX) {
        for (int s = 0; s < 5 && !c.isWallBroken(0); s++) {
            int idle = 0;
            while (c.isAttacking() && idle++ < 30) {
                c.stepFrame();
            }
            pinPlayerAtWall(c.player(), wallX);
            int hitsBefore = c.wallHits();
            pressAttack(c);
            int guard = 0;
            while (c.wallHits() == hitsBefore && guard++ < 25) {
                pinPlayerAtWall(c.player(), wallX);
                c.stepFrame();
            }
        }
        assertEquals(0, c.wallHp(0));
    }

    @Test
    void checkpointRestartPreBreaksWallsBehindPlayer() {
        ExploreController fromCp1 = new ExploreController(ExploreCatalog.level(2), 0, null, Weapon.SWORD);
        assertEquals(0, fromCp1.wallsBroken(), "从检查点 1 重开：两面墙都在前方");
        assertEquals(2, fromCp1.snapshot().walls().size());
        assertEquals(2, fromCp1.snapshot().wallsTotal());

        ExploreController fromCp2 = new ExploreController(ExploreCatalog.level(2), 1, null, Weapon.SWORD);
        assertTrue(fromCp2.isWallBroken(0), "从检查点 2 重开：墙 1 在出生点左侧应默认已破");
        assertFalse(fromCp2.isWallBroken(1), "墙 2 在检查点 2 右侧，需重新破开");
        assertEquals(1, fromCp2.wallsBroken());
        assertEquals(1, fromCp2.snapshot().walls().size());
        assertEquals(2140, fromCp2.snapshot().walls().get(0).x());
        assertEquals(3, fromCp2.snapshot().walls().get(0).hp());
        // 墙 1 不再挡路：从检查点 2 向左能走过 1640
        Player p = fromCp2.player();
        p.invincibleFrames = 100000;
        fromCp2.input().setLeft(true);
        for (int i = 0; i < 120; i++) {
            fromCp2.stepFrame();
        }
        fromCp2.input().setLeft(false);
        assertTrue(p.x < 1640, "墙 1 已默认破坏，应能向左走回墙 1 左侧，实际 x=" + p.x);
    }

    @Test
    void activatedCheckpointRefillsQuiverOnEveryRetouch() {
        ExploreLevel level = new ExploreLevel(1, "补给试验场", 1600, 0,
                60, GROUND - Player.HEIGHT,
                List.of(), List.of(new Checkpoint(300, GROUND - Checkpoint.DEFAULT_HEIGHT)),
                List.of(), List.of(), List.of(),
                1560, GROUND - ExploreLevel.GOAL_HEIGHT, 30.0);
        ExploreController c = controller(level, Weapon.BOW);
        Player p = c.player();
        // 首次碰触：激活并补满（满箭无变化）
        pinPlayerAt(p, 300);
        c.stepFrame();
        assertEquals(0, c.activeCheckpoint());
        assertEquals(12, c.ammo());
        double activatedAt = c.snapshot().checkpointActivatedAtMs();
        assertTrue(activatedAt >= 0);

        // 离开检查点射 3 箭
        for (int i = 0; i < 3; i++) {
            pinPlayerAt(p, 60);
            pressAttack(c);
            int guard = 0;
            while (c.isAttacking() && guard++ < 40) {
                pinPlayerAt(p, 60);
                c.stepFrame();
            }
        }
        assertEquals(9, c.ammo());

        // 回到已激活的检查点：补满，且不重复触发「检查点已激活」提示时刻
        pinPlayerAt(p, 300);
        c.stepFrame();
        assertEquals(12, c.ammo(), "再碰已激活检查点应补满箭袋");
        assertEquals(12, c.snapshot().weapon().ammo());
        assertEquals(activatedAt, c.snapshot().checkpointActivatedAtMs(), 1e-9,
                "补箭不应重复触发激活提示");
        // 满箭再碰无副作用
        pinPlayerAt(p, 300);
        c.stepFrame();
        assertEquals(12, c.ammo());
        assertEquals(activatedAt, c.snapshot().checkpointActivatedAtMs(), 1e-9);
    }

    // ===================== 第 2 关缩略通关走查 =====================

    @Test
    void levelTwoWalkthroughBreaksBothWallsAndClears() {
        ExploreController c = new ExploreController(ExploreCatalog.level(2), -1, null, Weapon.SWORD);
        Player p = c.player();
        p.invincibleFrames = 1_000_000; // 忽略沿途敌人接触伤害，专测墙体阻挡与终点
        assertEquals(2, c.snapshot().walls().size());

        // 检查点 1（x=700）
        pinPlayerAt(p, 700);
        c.stepFrame();
        assertEquals(0, c.activeCheckpoint(), "检查点 1 应被激活");

        // 墙 1（x=1640，两击破）
        breakWallWithSword(c, 0, 2);
        assertEquals(1, c.wallsBroken());

        // 检查点 2（x=1800，墙 1 之后）
        pinPlayerAt(p, 1800);
        c.stepFrame();
        assertEquals(1, c.activeCheckpoint(), "检查点 2 应被激活");

        // 墙 2（x=2140，三击破）
        breakWallWithSword(c, 1, 3);
        assertEquals(2, c.wallsBroken());
        assertEquals(5, c.wallHits(), "墙 1 两击 + 墙 2 三击 = 5 次命中");
        assertEquals(2, c.snapshot().wallsBroken());
        assertTrue(c.snapshot().walls().isEmpty());

        // 终点（x=2490）
        pinPlayerAt(p, c.level().goalX());
        c.stepFrame();
        assertEquals(GameState.Outcome.CLEARED, c.outcome(), "双墙破开后抵达终点应过关");
    }
}
