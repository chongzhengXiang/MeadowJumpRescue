package mygame.model;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

/**
 * 探索闯关武器数据表测试（D 阶段）：三把武器的帧数分段、判定框与朝左镜像、前冲 / 移动系数、
 * 箭袋参数，以及 {@link Arrow} 的平移与射程、{@link HitFx} 的 12 帧寿命。
 */
class WeaponTest {

    @Test
    void weaponFrameTableMatchesDesign() {
        assertEquals(5, Weapon.SWORD.startup());
        assertEquals(4, Weapon.SWORD.active());
        assertEquals(9, Weapon.SWORD.recovery());
        assertEquals(18, Weapon.SWORD.totalFrames());
        assertEquals(0.65, Weapon.SWORD.moveFactor(), 1e-9);
        assertEquals(4, Weapon.SWORD.lungePixels());
        assertTrue(Weapon.SWORD.isMelee());
        assertEquals(0, Weapon.SWORD.quiverSize());

        assertEquals(9, Weapon.SPEAR.startup());
        assertEquals(5, Weapon.SPEAR.active());
        assertEquals(12, Weapon.SPEAR.recovery());
        assertEquals(26, Weapon.SPEAR.totalFrames());
        assertEquals(0.0, Weapon.SPEAR.moveFactor(), 1e-9);
        assertEquals(12, Weapon.SPEAR.lungePixels());
        assertTrue(Weapon.SPEAR.isMelee());

        assertEquals(7, Weapon.BOW.startup());
        assertEquals(1, Weapon.BOW.active());
        assertEquals(10, Weapon.BOW.recovery());
        assertEquals(18, Weapon.BOW.totalFrames());
        assertEquals(0.5, Weapon.BOW.moveFactor(), 1e-9);
        assertEquals(0, Weapon.BOW.lungePixels());
        assertTrue(Weapon.BOW.isRanged());
        assertEquals(12, Weapon.BOW.quiverSize());
        assertEquals(420, Weapon.BOW.arrowRange());
        assertEquals("短刃", Weapon.SWORD.label());
        assertEquals("长枪", Weapon.SPEAR.label());
        assertEquals("短弓", Weapon.BOW.label());
    }

    @Test
    void activeFrameWindowCoversOnlyHitFrames() {
        // 短刃：0..4 前摇、5..8 命中、9..17 收招
        assertFalse(Weapon.SWORD.isActiveFrame(-1));
        assertFalse(Weapon.SWORD.isActiveFrame(0));
        assertFalse(Weapon.SWORD.isActiveFrame(4));
        for (int f = 5; f <= 8; f++) {
            assertTrue(Weapon.SWORD.isActiveFrame(f), "短刃命中帧应含 " + f);
        }
        assertFalse(Weapon.SWORD.isActiveFrame(9));
        assertFalse(Weapon.SWORD.isActiveFrame(17));

        // 长枪：9..13 命中
        assertFalse(Weapon.SPEAR.isActiveFrame(8));
        for (int f = 9; f <= 13; f++) {
            assertTrue(Weapon.SPEAR.isActiveFrame(f));
        }
        assertFalse(Weapon.SPEAR.isActiveFrame(14));

        // 短弓：只有第 7 帧（出箭帧）
        assertFalse(Weapon.BOW.isActiveFrame(6));
        assertTrue(Weapon.BOW.isActiveFrame(7));
        assertFalse(Weapon.BOW.isActiveFrame(8));
    }

    @Test
    void hitboxMirrorsAroundPlayerBoxWhenFacingLeft() {
        int px = 100;
        int py = 492;
        // 短刃朝右：x+28, y+8, 48×34；朝左：x-44（32-28-48）
        Weapon.HitBox swordR = Weapon.SWORD.hitbox(px, py, false, 5);
        assertNotNull(swordR);
        assertEquals(px + 28, swordR.x());
        assertEquals(py + 8, swordR.y());
        assertEquals(48, swordR.width());
        assertEquals(34, swordR.height());
        Weapon.HitBox swordL = Weapon.SWORD.hitbox(px, py, true, 5);
        assertEquals(px - 44, swordL.x());
        assertEquals(py + 8, swordL.y());
        assertEquals(48, swordL.width());

        // 长枪朝右：x+30, y+16, 84×22；朝左：x-82（32-30-84）
        Weapon.HitBox spearR = Weapon.SPEAR.hitbox(px, py, false, 9);
        assertNotNull(spearR);
        assertEquals(px + 30, spearR.x());
        assertEquals(py + 16, spearR.y());
        assertEquals(84, spearR.width());
        assertEquals(22, spearR.height());
        Weapon.HitBox spearL = Weapon.SPEAR.hitbox(px, py, true, 9);
        assertEquals(px - 82, spearL.x());
        assertEquals(84, spearL.width());

        // 非命中帧 / 短弓：返回 null
        assertNull(Weapon.SWORD.hitbox(px, py, false, 4));
        assertNull(Weapon.SWORD.hitbox(px, py, false, 9));
        assertNull(Weapon.SPEAR.hitbox(px, py, false, 8));
        assertNull(Weapon.BOW.hitbox(px, py, false, 7), "短弓没有近战判定框");
    }

    @Test
    void attackVelocityUsesFacingAndMoveFactor() {
        assertEquals(0.65 * GameConfig.PLAYER_SPEED, Weapon.SWORD.attackVelocity(false), 1e-9);
        assertEquals(-0.65 * GameConfig.PLAYER_SPEED, Weapon.SWORD.attackVelocity(true), 1e-9);
        assertEquals(0.0, Weapon.SPEAR.attackVelocity(false), 1e-9);
        assertEquals(0.0, Weapon.SPEAR.attackVelocity(true), 1e-9);
        assertEquals(0.5 * GameConfig.PLAYER_SPEED, Weapon.BOW.attackVelocity(false), 1e-9);
    }

    @Test
    void cycleWrapsAround() {
        assertEquals(Weapon.SPEAR, Weapon.SWORD.cycle(1));
        assertEquals(Weapon.BOW, Weapon.SWORD.cycle(-1));
        assertEquals(Weapon.SWORD, Weapon.BOW.cycle(1));
        assertEquals(Weapon.SWORD, Weapon.SWORD.cycle(3));
    }

    @Test
    void arrowMovesAndExpiresAtRange() {
        Arrow a = new Arrow(100, 500, false, 20);
        a.update();
        assertEquals(109, a.x);
        assertEquals(11, a.remainingRange);
        assertTrue(a.alive);
        a.update(); // 再飞 9px：剩余 2px 仍可飞
        assertEquals(118, a.x);
        assertEquals(2, a.remainingRange);
        assertTrue(a.alive);
        a.update(); // 射程用尽
        assertEquals(127, a.x);
        assertFalse(a.alive, "射程用尽后箭矢应失效");
        assertEquals(9, a.velocityX());

        Arrow left = new Arrow(300, 500, true, 420);
        left.update();
        assertEquals(291, left.x);
        assertEquals(-9, left.velocityX());

        Arrow empty = new Arrow(10, 10, false, 0);
        assertFalse(empty.alive);
    }

    @Test
    void hitFxLivesTwelveFramesThenExpires() {
        HitFx fx = new HitFx(100, 480, 32, 24, false);
        assertEquals(116, fx.centerX());
        assertEquals(492, fx.centerY());
        assertEquals(0.0, fx.progress(), 1e-9);
        for (int i = 0; i < 11; i++) {
            fx.tick();
            assertFalse(fx.expired());
        }
        fx.tick();
        assertEquals(12, fx.ageFrames);
        assertTrue(fx.expired());
        assertEquals(1.0, fx.progress(), 1e-9);
    }

    @Test
    void enemyOnHitDefaultsToStompBehaviourAndTurtleShells() {
        Hedgehog h = new Hedgehog(100, 516, 1);
        h.alive = true;
        h.spawned = true;
        h.onHit();
        assertFalse(h.alive, "刺猬被武器命中应死亡");
        assertFalse(h.canBeStomped());

        Turtle t = new Turtle(100, 516, 1);
        t.alive = true;
        t.spawned = true;
        t.onHit();
        assertTrue(t.alive);
        assertTrue(t.isShell(), "乌龟被武器命中应缩壳而不是直接消失");
    }
}
