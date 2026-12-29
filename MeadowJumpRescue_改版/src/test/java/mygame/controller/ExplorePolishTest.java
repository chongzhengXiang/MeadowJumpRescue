package mygame.controller;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import mygame.model.Enemy;
import mygame.model.EnemyKind;
import mygame.model.ExploreLevel;
import mygame.model.GameConfig;
import mygame.model.Player;
import mygame.model.Slime;
import mygame.model.Weapon;
import org.junit.jupiter.api.Test;

/**
 * A 阶段手感打磨（控制器级）：攻击输入缓冲（8 帧窗口接刀 / 超时丢弃 / 不连发）、
 * 快照暴露 weaponKills（命中音效差分）、空箭袋按 J 的 attackDenied 单帧标记。
 */
class ExplorePolishTest {

    private static final int GROUND = GameConfig.GROUND_TOP;

    private static ExploreLevel arena(List<ExploreLevel.EnemySpawn> spawns) {
        return new ExploreLevel(1, "打磨试验场", 1600, 0,
                60, GROUND - Player.HEIGHT,
                List.of(), List.of(),
                List.of(new ExploreLevel.Section(0, spawns)),
                List.of(), List.of(),
                1560, 0, 30.0);
    }

    private static ExploreController controller(ExploreLevel level, Weapon weapon) {
        return new ExploreController(level, -1, null, weapon);
    }

    private static void pressAttack(ExploreController c) {
        c.input().setAttack(true);
        c.stepFrame();
        c.input().setAttack(false);
    }

    /** 步进到快照显示指定攻击帧（到达返回 true）。 */
    private static boolean stepUntilAttackFrame(ExploreController c, int frame, int maxFrames) {
        for (int i = 0; i < maxFrames; i++) {
            if (c.snapshot().weapon().attackFrame() == frame) {
                return true;
            }
            c.stepFrame();
        }
        return c.snapshot().weapon().attackFrame() == frame;
    }

    // ===================== A2 攻击输入缓冲 =====================

    @Test
    void bufferedPressNearRecoveryEndChainsNextAttack() {
        ExploreController c = controller(arena(List.of()), Weapon.SWORD);
        pressAttack(c);
        assertEquals(0, c.snapshot().weapon().attackFrame());
        // 走到收招末段（第 14 帧，距收招结束还剩 4 帧，在 8 帧缓冲窗口内）
        assertTrue(stepUntilAttackFrame(c, 14, 30), "应能走到短刃收招第 14 帧");
        pressAttack(c); // 收招中按 J：按下沿被缓存，而不是丢弃
        assertTrue(c.isAttacking());
        int guard = 0;
        // 不松手也不新按键，等待自动接上下一刀：快照应再次回到第 0 帧
        while (c.snapshot().weapon().attackFrame() != 0 && guard < 10) {
            c.stepFrame();
            guard++;
        }
        assertEquals(0, c.snapshot().weapon().attackFrame(), "收招结束当帧应自动接上缓存的攻击");
        assertTrue(c.isAttacking(), "第 0 帧快照对应控制器已进入新一次攻击");
        assertTrue(guard <= 6, "接刀应在收招结束后立刻发生，实际等待 " + guard + " 帧");
        // 这一刀是缓存兑现的，不会继续自动连发：跑完整套后恢复空闲
        int after = 0;
        while (c.isAttacking() && after++ < 40) {
            c.stepFrame();
        }
        assertFalse(c.isAttacking(), "缓存只兑现一次，不应无限连发");
        assertTrue(after <= 19, "接上的这一刀仍是完整的 18 帧");
    }

    @Test
    void bufferedPressTooEarlyExpiresAndDoesNotChain() {
        ExploreController c = controller(arena(List.of()), Weapon.SWORD);
        pressAttack(c);
        assertEquals(0, c.snapshot().weapon().attackFrame());
        // 前摇刚开始就再按一次 J：距收招结束还有 17 帧，超过 8 帧缓冲窗口
        pressAttack(c);
        assertTrue(c.isAttacking());
        // 走完整套：第 18 帧（收招末帧）之后应回到空闲，没有被缓存接刀
        int steps = 0;
        while (c.isAttacking() && steps++ < 40) {
            c.stepFrame();
        }
        assertFalse(c.isAttacking(), "过早的按键应在 8 帧窗口后过期，不接刀");
        assertEquals(18, steps + 2, "两次按键合起来仍只打出一整套 18 帧");
        for (int i = 0; i < 5; i++) {
            c.stepFrame();
            assertFalse(c.isAttacking(), "缓冲已过期，后续帧不应突然出刀");
        }
    }

    @Test
    void holdingAttackDoesNotAutoRepeat() {
        ExploreController c = controller(arena(List.of()), Weapon.SWORD);
        c.input().setAttack(true);
        int attacks = 0;
        boolean wasAttacking = false;
        for (int i = 0; i < 60; i++) {
            c.stepFrame();
            if (c.isAttacking() && !wasAttacking) {
                attacks++;
            }
            wasAttacking = c.isAttacking();
        }
        assertEquals(1, attacks, "按住 J 只触发一次攻击（只认按下沿）");
    }

    @Test
    void bufferedBowShotChainsAndConsumesSecondArrow() {
        ExploreController c = controller(arena(List.of()), Weapon.BOW);
        pressAttack(c);
        assertEquals(0, c.snapshot().weapon().attackFrame());
        assertEquals(12, c.snapshot().weapon().ammo(), "起手帧尚未出箭");
        assertTrue(stepUntilAttackFrame(c, 13, 30), "应能走到短弓收招第 13 帧");
        assertEquals(11, c.snapshot().weapon().ammo(), "第一箭已出");
        pressAttack(c); // 收招中按 J：缓存第二箭
        int guard = 0;
        while (c.snapshot().weapon().attackFrame() != 0 && guard < 10) {
            c.stepFrame();
            guard++;
        }
        assertEquals(0, c.snapshot().weapon().attackFrame(), "短弓收招中按 J 也应接上第二箭");
        assertTrue(stepUntilAttackFrame(c, Weapon.BOW.startup(), 30), "第二箭应到达出箭帧");
        assertEquals(10, c.snapshot().weapon().ammo(), "第二箭出箭后箭袋再减 1");
    }

    // ===================== A1 快照事件字段 =====================

    @Test
    void weaponKillsIsPublishedInSnapshotForHitSoundDiff() {
        ExploreLevel level = arena(List.of(
                new ExploreLevel.EnemySpawn(EnemyKind.SLIME, 420, GROUND - Slime.HEIGHT, 1)));
        ExploreController c = controller(level, Weapon.SWORD);
        assertEquals(0, c.snapshot().weaponKills(), "开局快照 weaponKills 为 0");
        for (int i = 0; i < 45; i++) {
            c.stepFrame();
        }
        Enemy e = c.enemies().stream().filter(en -> en.spawned).findFirst().orElseThrow();
        pressAttack(c);
        int guard = 0;
        while (c.snapshot().weaponKills() == 0 && guard++ < 12) {
            e.x = 106;
            e.y = GROUND - e.height;
            e.vy = 0;
            c.stepFrame();
        }
        assertEquals(1, c.snapshot().weaponKills(), "命中当帧快照 weaponKills 应变为 1（界面据此播命中音）");
        assertTrue(c.snapshot().hitFx().size() >= 1);
        assertEquals(1, c.weaponKills());
    }

    @Test
    void emptyQuiverPressIsPublishedAsSingleFrameAttackDenied() {
        ExploreController c = controller(arena(List.of()), Weapon.BOW);
        for (int shot = 0; shot < 12; shot++) {
            pressAttack(c);
            int guard = 0;
            while (c.isAttacking() && guard++ < 40) {
                c.stepFrame();
            }
        }
        assertEquals(0, c.snapshot().weapon().ammo(), "12 箭应全部射完");
        assertEquals(0, c.ammo());
        assertFalse(c.snapshot().attackDenied(), "平时 attackDenied 为 false");

        pressAttack(c); // 空箭袋按 J
        assertFalse(c.isAttacking(), "空箭袋不得进入攻击状态");
        assertEquals(-1, c.snapshot().weapon().attackFrame());
        assertTrue(c.snapshot().attackDenied(), "空箭袋按下当帧快照应标记 attackDenied（播提示音）");

        c.stepFrame();
        assertFalse(c.snapshot().attackDenied(), "attackDenied 只存活 1 帧，下一帧自动清零");
        assertFalse(c.isAttacking());
        // 缓冲在空箭袋下随时间过期，之后补箭也不会突然自动射
        for (int i = 0; i < 10; i++) {
            c.stepFrame();
        }
        assertFalse(c.isAttacking());
    }

    @Test
    void meleeAttackDeniedStaysFalse() {
        ExploreController c = controller(arena(List.of()), Weapon.SWORD);
        pressAttack(c);
        assertFalse(c.snapshot().attackDenied(), "近战武器没有箭袋，不会出现空箭袋拒绝");
        assertTrue(c.isAttacking());
    }
}
