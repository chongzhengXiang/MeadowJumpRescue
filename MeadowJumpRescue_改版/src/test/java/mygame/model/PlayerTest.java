package mygame.model;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

/** 玩家模型：起跳、下潜、冲刺、复活与无敌 / 硬直状态。 */
class PlayerTest {

    @Test
    void jumpOnlyOnGroundAndNoDoubleJump() {
        Player p = new Player(384, 492);
        p.onGround = false;
        assertFalse(p.jump());
        p.onGround = true;
        assertTrue(p.jump());
        assertEquals(GameConfig.JUMP_VELOCITY, p.vy);
        assertFalse(p.onGround);
        assertFalse(p.jump(), "空中不能二段跳");
    }

    @Test
    void fastFallSetsAtLeastTwelve() {
        Player p = new Player(384, 300);
        p.onGround = false;
        p.vy = 3;
        p.fastFall();
        assertEquals(12, p.vy);
        p.vy = 15; // 已经比 12 快时不下调
        p.fastFall();
        assertEquals(15, p.vy);
        p.onGround = true;
        p.vy = 0;
        p.fastFall();
        assertEquals(0, p.vy, "地面上按↓不生效");
    }

    @Test
    void respawnResetsPositionAndVelocity() {
        Player p = new Player(100, 300);
        p.vx = 7;
        p.vy = -12;
        p.onGround = true;
        p.respawnAt(384, 492);
        assertEquals(384, p.x);
        assertEquals(492, p.y);
        assertEquals(492, p.prevY);
        assertEquals(0, p.vx);
        assertEquals(0, p.vy);
    }

    @Test
    void poseChangesWithState() {
        Player p = new Player(384, 492);
        p.onGround = true;
        p.vx = 0;
        p.update(1.0);
        assertEquals(Player.Pose.IDLE, p.pose());

        p.vx = 5;
        p.update(1.0);
        assertEquals(Player.Pose.RUN_A, p.pose());
        assertFalse(p.isFacingLeft());
        for (int i = 0; i < 6; i++) {
            p.update(1.0);
        }
        assertEquals(Player.Pose.RUN_B, p.pose());

        p.vx = -5;
        p.onGround = false;
        p.update(1.0);
        assertEquals(Player.Pose.JUMP, p.pose());
        assertTrue(p.isFacingLeft());
    }

    @Test
    void invincibleAndStunCounters() {
        Player p = new Player(384, 492);
        assertFalse(p.isInvincible());
        p.beginInvincible(36);
        p.beginStun(12);
        assertTrue(p.isInvincible());
        assertTrue(p.isStunned());
        for (int i = 0; i < 12; i++) {
            p.stunFrames--;
        }
        assertFalse(p.isStunned());
        assertTrue(p.isInvincible(), "硬直先于无敌结束");
        for (int i = 0; i < 36; i++) {
            p.invincibleFrames--;
        }
        assertFalse(p.isInvincible());
    }
}
