package mygame.controller;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.BitSet;
import java.util.List;
import mygame.model.Bat;
import mygame.model.Checkpoint;
import mygame.model.Enemy;
import mygame.model.EnemyKind;
import mygame.model.ExploreLevel;
import mygame.model.GameConfig;
import mygame.model.Hedgehog;
import mygame.model.Player;
import mygame.model.Slime;
import mygame.model.Turtle;
import mygame.model.Weapon;
import org.junit.jupiter.api.Test;

/**
 * 探索闯关 D 阶段武器系统测试（控制器级）：短刃 / 长枪 / 短弓命中、锁朝向与移动覆盖、
 * 顿帧震屏、贯穿与单次结算、箭袋 / 出箭 / 补箭、受伤取消攻击并清箭、同帧先武器后接触伤害。
 */
class ExploreAttackTest {

    private static final int GROUND = GameConfig.GROUND_TOP;

    // ===================== 工具 =====================

    private static ExploreLevel arena(List<ExploreLevel.EnemySpawn> spawns) {
        return arena(spawns, List.of(), List.of());
    }

    private static ExploreLevel arena(List<ExploreLevel.EnemySpawn> spawns,
                                      List<Checkpoint> checkpoints,
                                      List<GameConfig.Platform> platforms) {
        return new ExploreLevel(1, "武器试验场", 1600, 0,
                60, GROUND - Player.HEIGHT,
                platforms, checkpoints,
                List.of(new ExploreLevel.Section(0, spawns)),
                List.of(), List.of(),
                1560, 0, 30.0);
    }

    private static ExploreController controller(ExploreLevel level, Weapon weapon) {
        return new ExploreController(level, -1, null, weapon);
    }

    /** 跑若干帧让 0.6s 预警结束、敌人正式入场（玩家站在出生点，远离落点）。 */
    private static void waitSpawned(ExploreController c) {
        for (int i = 0; i < 45; i++) {
            c.stepFrame();
        }
    }

    private static Enemy onlySpawned(ExploreController c) {
        return c.enemies().stream().filter(e -> e.spawned).findFirst().orElseThrow();
    }

    /** 按一次攻击键（只产生一次按下沿，随后松开，避免按住连发）。 */
    private static void pressAttack(ExploreController c) {
        c.input().setAttack(true);
        c.stepFrame();
        c.input().setAttack(false);
    }

    private static void pin(Enemy e, int x, int y) {
        e.x = x;
        e.y = y;
        e.vy = 0;
    }

    // ===================== 默认值与短刃 =====================

    @Test
    void defaultConstructorFallsBackToSwordWithEmptyWeaponView() {
        ExploreController c = new ExploreController(arena(List.of()));
        assertEquals(Weapon.SWORD, c.weapon());
        ExploreSnapshot.WeaponView wv = c.snapshot().weapon();
        assertEquals(Weapon.SWORD, wv.weapon());
        assertEquals(-1, wv.attackFrame());
        assertFalse(wv.attacking());
        assertEquals(0, wv.ammo());
        assertEquals(0, wv.quiver(), "近战武器没有箭袋");
        assertTrue(c.snapshot().arrows().isEmpty());
        assertTrue(c.snapshot().hitFx().isEmpty());
        // 旧三参构造同样默认短刃
        ExploreController legacy = new ExploreController(arena(List.of()), -1, new BitSet());
        assertEquals(Weapon.SWORD, legacy.weapon());
    }

    @Test
    void swordKillsBatSlimeAndHedgehogInOneSwing() {
        swordKillCheck(EnemyKind.BAT, false);
        swordKillCheck(EnemyKind.SLIME, false);
        swordKillCheck(EnemyKind.HEDGEHOG, false);
    }

    @Test
    void swordSendsTurtleIntoShellInsteadOfKilling() {
        swordKillCheck(EnemyKind.TURTLE, true);
    }

    private static void swordKillCheck(EnemyKind kind, boolean expectShell) {
        int spawnY = switch (kind) {
            case BAT -> 505;
            case SLIME -> GROUND - Slime.HEIGHT;
            default -> GROUND - 24;
        };
        ExploreLevel level = arena(List.of(new ExploreLevel.EnemySpawn(kind, 420, spawnY, 1)));
        ExploreController c = controller(level, Weapon.SWORD);
        waitSpawned(c);
        Enemy e = onlySpawned(c);
        pressAttack(c);
        assertTrue(c.isAttacking(), "按下攻击沿后应进入攻击");
        assertEquals(0, c.snapshot().weapon().attackFrame(), "起手当帧快照应显示第 0 帧（前摇首帧）");

        int pinX = 106;
        int pinY = kind == EnemyKind.BAT ? spawnY : GROUND - e.height;
        for (int i = 0; i < 10 && c.weaponKills() == 0; i++) {
            pin(e, pinX, pinY);
            c.stepFrame();
        }
        assertEquals(1, c.weaponKills(), kind + " 应被短刃命中一次");
        assertEquals(0, c.stomps(), "武器击杀不计入踩踏数");
        if (expectShell) {
            assertTrue(e.alive);
            assertTrue(e.isShell(), "乌龟被武器命中应缩壳");
        } else {
            assertFalse(e.alive, kind + " 被短刃命中应死亡（刺猬也可被武器击杀）");
        }
        // 命中帧反馈：星爆特效与震屏
        assertEquals(1, c.hitFx().size());
        assertTrue(c.snapshot().shakeFrames() > 0, "命中应触发震屏");
        // 顿帧：命中当帧之后 3 帧逻辑冻结（帧号与用时都不前进）
        long frozenFrame = c.framesStepped();
        double frozenMs = c.elapsedMs();
        for (int i = 0; i < 3; i++) {
            c.stepFrame();
            assertEquals(frozenFrame, c.framesStepped(), "顿帧期间帧号不应前进");
            assertEquals(frozenMs, c.elapsedMs(), 1e-9, "顿帧期间用时不应前进");
        }
        c.stepFrame();
        assertEquals(frozenFrame + 1, c.framesStepped(), "顿帧结束后应恢复推进");
    }

    @Test
    void swordLocksFacingAndIgnoresJumpWhileAttacking() {
        ExploreController c = controller(arena(List.of()), Weapon.SWORD);
        Player p = c.player();
        pressAttack(c);
        c.input().setLeft(true); // 反向键无效
        c.input().setJump(true); // 跳跃输入被忽略
        double xAfterPress = p.x;
        assertTrue(xAfterPress > 60, "短刃起手第一帧应朝前小步前冲");
        int guard = 0;
        while (c.isAttacking() && guard++ < 40) {
            double before = p.x;
            c.stepFrame();
            if (c.isAttacking()) {
                assertFalse(p.isFacingLeft(), "攻击中不得转向");
                assertTrue(p.x >= before, "攻击中只许沿朝向前进，反向键无效");
                assertTrue(p.onGround && p.vy == 0, "攻击中应忽略跳跃输入");
            }
        }
        assertEquals(18, guard + 1, "短刃整套 18 帧（起手帧已走 1 帧）");
        // 收招结束后反向键恢复生效，且不会补跳（缓冲未记录被忽略的跳跃）
        double xEnd = p.x;
        c.stepFrame();
        c.stepFrame();
        assertTrue(p.x < xEnd, "攻击结束后左键应恢复生效");
        assertTrue(p.onGround && p.vy == 0, "被忽略的跳跃不应在收招后补跳");
    }

    @Test
    void swordCanBeSwungInMidAir() {
        ExploreController c = controller(arena(List.of()), Weapon.SWORD);
        Player p = c.player();
        p.y = 300;
        p.onGround = false;
        p.vy = 0;
        pressAttack(c);
        assertTrue(c.isAttacking(), "空中也应能起手挥砍");
        c.stepFrame();
        assertTrue(p.y > 300, "攻击中仍受重力下落");
    }

    // ===================== 长枪 =====================

    @Test
    void spearPiercesTwoEnemiesOnceEachAndLungesTwelvePixels() {
        ExploreLevel level = arena(List.of(
                new ExploreLevel.EnemySpawn(EnemyKind.TURTLE, 420, GROUND - Turtle.HEIGHT, 1),
                new ExploreLevel.EnemySpawn(EnemyKind.TURTLE, 520, GROUND - Turtle.HEIGHT, 1)));
        ExploreController c = controller(level, Weapon.SPEAR);
        waitSpawned(c);
        List<Enemy> spawned = c.enemies().stream().filter(e -> e.spawned).toList();
        assertEquals(2, spawned.size());
        Enemy e1 = spawned.get(0);
        Enemy e2 = spawned.get(1);
        Player p = c.player();
        pressAttack(c);
        c.input().setRight(true); // 长枪攻击中水平速度强制为 0，右键也推不动
        for (int i = 0; i < 12 && c.weaponKills() == 0; i++) {
            if (c.attackFrame() < Weapon.SPEAR.startup()) {
                assertEquals(60, p.x, "前摇期间长枪应锁定水平位置");
            }
            pin(e1, 118, GROUND - Turtle.HEIGHT);
            pin(e2, 170, GROUND - Turtle.HEIGHT);
            c.stepFrame();
        }
        assertEquals(2, c.weaponKills(), "一枪应贯穿排队的两个敌人");
        assertEquals(2, c.hitFx().size());
        assertEquals(0, c.stomps());
        assertTrue(e1.isShell() && e2.isShell(), "两只乌龟都应缩壳");
        assertEquals(72, p.x, "命中帧首帧应朝前冲 12px（60 → 72）");
        assertEquals(Weapon.SPEAR.startup(), c.snapshot().weapon().attackFrame(),
                "命中当帧快照应停留在命中首帧");
        // 命中后的顿帧 3 帧
        long frozen = c.framesStepped();
        for (int i = 0; i < 3; i++) {
            c.stepFrame();
            assertEquals(frozen, c.framesStepped(), "长枪命中顿帧 3 帧");
        }
        // 顿帧后继续跑完整个命中段：同一枪不会对同一敌人反复结算
        int guard = 0;
        while (c.isAttacking() && guard++ < 40) {
            c.stepFrame();
        }
        assertEquals(2, c.weaponKills(), "贯穿同一枪每个敌人只结算一次");
    }

    @Test
    void spearLungeClampsAtWorldEdge() {
        ExploreController c = controller(arena(List.of()), Weapon.SPEAR);
        Player p = c.player();
        p.x = 0;
        p.setFacingLeft(true);
        pressAttack(c);
        int guard = 0;
        while (c.attackFrame() < Weapon.SPEAR.startup() && guard++ < 20) {
            c.stepFrame();
        }
        assertEquals(Weapon.SPEAR.startup(), c.attackFrame());
        assertEquals(0, p.x, "朝左前冲应被世界左边界夹住");
    }

    // ===================== 短弓 =====================

    @Test
    void bowFiresArrowAtFireFrameConsumesAmmoAndKillsSlime() {
        ExploreLevel level = arena(List.of(
                new ExploreLevel.EnemySpawn(EnemyKind.SLIME, 420, GROUND - Slime.HEIGHT, 1)));
        ExploreController c = controller(level, Weapon.BOW);
        assertEquals(12, c.ammo());
        assertEquals(12, c.snapshot().weapon().quiver());
        waitSpawned(c);
        Enemy e = onlySpawned(c);
        e.x = 230;
        e.y = GROUND - Slime.HEIGHT;
        e.vy = 0;

        pressAttack(c);
        assertTrue(c.isAttacking());
        assertEquals(12, c.ammo(), "前摇期间不应扣箭");
        assertTrue(c.snapshot().arrows().isEmpty(), "出箭帧之前不应有箭矢");
        double pressFrame = c.elapsedMs();

        // 前摇 7 帧：推进到出箭帧（attackFrame == startup）
        int guard = 0;
        while (c.ammo() == 12 && guard++ < 15) {
            pin(e, 230, GROUND - Slime.HEIGHT);
            c.stepFrame();
        }
        assertEquals(11, c.ammo(), "出箭帧应消耗 1 支箭");
        assertEquals(7, c.snapshot().weapon().attackFrame(), "出箭帧即命中段首帧（第 7 帧）");
        assertEquals(1, c.snapshot().arrows().size());
        ExploreSnapshot.ArrowView av = c.snapshot().arrows().get(0);
        assertFalse(av.facingLeft());
        assertTrue(av.x() > 100, "箭矢应从玩家身前飞出");
        assertTrue(c.elapsedMs() > pressFrame);

        // 继续推进：箭矢命中史莱姆（地面平射也要打到矮个史莱姆），命中后箭消失
        guard = 0;
        while (c.weaponKills() == 0 && guard++ < 40) {
            pin(e, 230, GROUND - Slime.HEIGHT);
            c.stepFrame();
        }
        assertEquals(1, c.weaponKills(), "箭矢应命中史莱姆");
        assertFalse(e.alive);
        assertTrue(c.snapshot().arrows().isEmpty(), "命中后箭矢消失");
        assertEquals(11, c.ammo(), "命中不再额外耗箭");
        assertEquals(1, c.hitFx().size());
        assertTrue(c.snapshot().shakeFrames() > 0);
        // 箭矢命中顿帧 2 帧
        long frozen = c.framesStepped();
        c.stepFrame();
        c.stepFrame();
        assertEquals(frozen, c.framesStepped(), "箭矢命中顿帧 2 帧");
        c.stepFrame();
        assertEquals(frozen + 1, c.framesStepped());
    }

    private static void fireBowShot(ExploreController c) {
        int before = c.ammo();
        pressAttack(c);
        int guard = 0;
        while (c.isAttacking() && guard++ < 40) {
            c.stepFrame();
        }
        assertEquals(before - 1, c.ammo(), "每发应恰好耗 1 支箭");
        assertFalse(c.isAttacking());
    }

    @Test
    void emptyQuiverDoesNotStartAttackAndCheckpointRefillsIt() {
        ExploreLevel level = arena(List.of(),
                List.of(new Checkpoint(400, GROUND - Checkpoint.DEFAULT_HEIGHT)),
                List.of());
        ExploreController c = controller(level, Weapon.BOW);
        for (int i = 0; i < 12; i++) {
            // 每发攻击期间短弓会朝前行进约 36px，先拉回出生点，避免撞到 400 处的检查点补箭
            Player p = c.player();
            p.x = 60;
            p.y = GROUND - Player.HEIGHT;
            p.onGround = true;
            p.vy = 0;
            fireBowShot(c);
        }
        assertEquals(0, c.ammo());
        assertEquals(0, c.snapshot().weapon().ammo());
        Player p = c.player();
        double xBefore = p.x;
        int arrowsBefore = c.snapshot().arrows().size();
        pressAttack(c);
        assertFalse(c.isAttacking(), "空箭袋按 J 不应进入攻击（避免锁死自己）");
        assertEquals(xBefore, p.x, 1e-9, "空箭袋不应触发攻击移动覆盖");
        assertTrue(c.snapshot().arrows().size() <= arrowsBefore, "空箭袋按 J 不应再射出新的箭矢");

        // 碰检查点：激活同时补满箭袋
        p.x = 400;
        p.y = GROUND - Player.HEIGHT;
        p.onGround = true;
        p.vy = 0;
        c.stepFrame();
        assertEquals(0, c.activeCheckpoint(), "检查点应被激活");
        assertEquals(12, c.ammo(), "检查点应补满箭袋");
        assertEquals(12, c.snapshot().weapon().ammo());
    }

    @Test
    void hurtCancelsAttackClearsArrowsAndRefillsQuiver() {
        ExploreLevel level = arena(List.of(
                new ExploreLevel.EnemySpawn(EnemyKind.TURTLE, 420, GROUND - Turtle.HEIGHT, 1)));
        ExploreController c = controller(level, Weapon.BOW);
        waitSpawned(c);
        Enemy e = onlySpawned(c);
        e.x = 500;
        e.y = GROUND - e.height;

        pressAttack(c);
        int guard = 0;
        while (c.ammo() == 12 && guard++ < 15) {
            c.stepFrame();
        }
        assertEquals(11, c.ammo());
        assertTrue(c.isAttacking(), "出箭后应在收招阶段");
        assertFalse(c.snapshot().arrows().isEmpty(), "此时箭矢还在飞");
        // 把乌龟按到玩家身上：下一帧接触伤害 → 受伤取消攻击、清箭、补满箭袋
        Player p = c.player();
        pin(e, p.x + 6, p.y + 20);
        p.invincibleFrames = 0;
        c.stepFrame();
        assertEquals(2, c.lives(), "应扣 1 条命");
        assertFalse(c.isAttacking(), "受伤应取消当前攻击");
        assertTrue(c.snapshot().arrows().isEmpty(), "受伤应清掉在飞箭矢");
        assertEquals(12, c.ammo(), "受伤重生应补满箭袋");
        assertEquals(c.snapshot().weapon().ammo(), 12);
        assertTrue(p.isInvincible());
    }

    @Test
    void arrowDisappearsWhenBlockedByPlatform() {
        // 低矮平台横在箭矢高度（y=505..521）上，史莱姆在平台后面
        List<GameConfig.Platform> platforms = List.of(new GameConfig.Platform(200, 505, 120, 16));
        ExploreLevel level = arena(List.of(
                new ExploreLevel.EnemySpawn(EnemyKind.SLIME, 420, GROUND - Slime.HEIGHT, 1)),
                List.of(), platforms);
        ExploreController c = controller(level, Weapon.BOW);
        waitSpawned(c);
        Enemy e = onlySpawned(c);
        e.x = 400;
        e.y = GROUND - Slime.HEIGHT;
        e.vy = 0;

        pressAttack(c);
        int guard = 0;
        while (c.isAttacking() && guard++ < 40) {
            pin(e, 400, GROUND - Slime.HEIGHT);
            c.stepFrame();
        }
        // 箭矢被平台挡下：不会命中后面的史莱姆，也不会留在场上
        for (int i = 0; i < 40; i++) {
            c.stepFrame();
        }
        assertEquals(0, c.weaponKills(), "箭矢应被平台挡下，打不到后面的敌人");
        assertTrue(e.alive);
        assertTrue(c.snapshot().arrows().isEmpty(), "撞平台的箭矢应消失");
    }

    @Test
    void weaponHitIsResolvedBeforeSameFrameContactDamage() {
        ExploreLevel level = arena(List.of(
                new ExploreLevel.EnemySpawn(EnemyKind.SLIME, 420, GROUND - Slime.HEIGHT, 1)));
        ExploreController c = controller(level, Weapon.SWORD);
        waitSpawned(c);
        Enemy e = onlySpawned(c);
        // 玩家 5 帧前摇小步前进：第 4 帧右缘正好 105，第 5 帧右缘 108 与 x=105 的史莱姆相交；
        // 第 5 帧同时是短刃命中首帧 —— 武器先结算，史莱姆先死，玩家不掉血。
        pressAttack(c);
        for (int i = 0; i < 10 && c.weaponKills() == 0; i++) {
            pin(e, 105, GROUND - Slime.HEIGHT);
            c.stepFrame();
        }
        assertEquals(1, c.weaponKills());
        assertFalse(e.alive);
        assertEquals(3, c.lives(), "同帧先结算武器，杀死敌人后不应再受接触伤害");
    }

    @Test
    void arrowStartsBehindPlayerWhenFacingLeft() {
        ExploreController c = controller(arena(List.of()), Weapon.BOW);
        Player p = c.player();
        p.x = 300;
        p.setFacingLeft(true);
        pressAttack(c);
        int guard = 0;
        while (c.ammo() == 12 && guard++ < 15) {
            c.stepFrame();
        }
        assertEquals(11, c.ammo());
        assertTrue(p.isFacingLeft(), "攻击中应保持朝左");
        ExploreSnapshot.ArrowView av = c.snapshot().arrows().get(0);
        assertTrue(av.facingLeft());
        assertTrue(av.x() < p.x + 4, "朝左出箭应在玩家左侧（x-18 起）");
        // 朝左推进 1 帧后继续向左飞
        int xNow = av.x();
        c.stepFrame();
        if (!c.snapshot().arrows().isEmpty()) {
            assertTrue(c.snapshot().arrows().get(0).x() < xNow, "朝左箭矢应向左飞");
        }
    }

    @Test
    void inputClearAlsoClearsAttackEdge() {
        ExploreController c = controller(arena(List.of()), Weapon.SWORD);
        c.input().setAttack(true);
        c.input().clear();
        c.stepFrame();
        assertFalse(c.isAttacking(), "clear() 应同时清掉攻击按下沿");
        assertNotNull(c.snapshot()); // 控制器仍正常发布快照
    }
}
