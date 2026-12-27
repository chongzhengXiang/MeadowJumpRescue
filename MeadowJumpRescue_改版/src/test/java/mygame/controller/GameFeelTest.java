package mygame.controller;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Random;
import mygame.model.Ball;
import mygame.model.Bat;
import mygame.model.CoopCatalog;
import mygame.model.Enemy;
import mygame.model.GameConfig;
import mygame.model.GameMode;
import mygame.model.Player;
import org.junit.jupiter.api.Test;

/**
 * 手感三件套的回归测试：土狼时间、跳跃缓冲、踩踏顿帧 + 震屏。
 *
 * <p>这些机制只影响操作手感与画面反馈，不改变起跳初速、重力、最大下落速度等既有物理数值；
 * 测试全部无界面手动跑帧，结果可重复。</p>
 */
class GameFeelTest {

    // ===================== 土狼时间（模型层） =====================

    @Test
    void coyoteWindowRefreshesOnGroundAndAllowsJumpJustAfterLeaving() {
        Player p = new Player(100, 100);
        p.onGround = true;
        p.update(1.0);
        assertEquals(GameConfig.COYOTE_FRAMES, p.coyoteFrames, "站在地面时土狼窗口保持满格");

        p.onGround = false; // 模拟刚走下平台
        assertTrue(p.jump(), "离开地面 6 帧内仍允许起跳");
        assertEquals(GameConfig.JUMP_VELOCITY, p.vy);
        assertFalse(p.jump(), "土狼起跳后窗口立即清空，不能二段跳");
    }

    @Test
    void coyoteWindowExpiresAfterConfiguredFrames() {
        Player p = new Player(100, 100);
        p.onGround = true;
        p.update(1.0);
        p.onGround = false;
        for (int i = 0; i < GameConfig.COYOTE_FRAMES; i++) {
            p.update(1.0);
        }
        assertFalse(p.jump(), "宽限帧数耗尽后与普通空中一致，不能起跳");
    }

    @Test
    void dropThroughClearsCoyoteWindow() {
        Player p = new Player(100, 100);
        p.onGround = true;
        p.update(1.0);
        GameConfig.Platform platform = new GameConfig.Platform(0, 148, 800, 12);
        assertTrue(p.dropThrough(platform));
        assertFalse(p.jump(), "主动穿落不给土狼窗口，避免空中多一次起跳");
    }

    // ===================== 跳跃缓冲（控制器层） =====================

    @Test
    void jumpPressedJustBeforeLandingFiresOnLanding() {
        GameController c = quiet(GameMode.ENDLESS);
        Player p = c.player();
        p.y = GameConfig.GROUND_TOP - Player.HEIGHT - 20; // 离地 20px 开始下落
        p.prevY = p.y;
        p.vy = 8;
        p.onGround = false;
        p.coyoteFrames = 0;

        c.input().setJump(true);
        c.stepFrame();
        assertFalse(c.snapshot().justJumped(), "空中按下当帧不起跳");
        c.input().setJump(false);

        boolean jumped = false;
        for (int i = 0; i < GameConfig.JUMP_BUFFER_FRAMES; i++) {
            c.stepFrame();
            if (c.snapshot().justJumped()) {
                jumped = true;
                break;
            }
        }
        assertTrue(jumped, "落地后应靠跳跃缓冲自动起跳");
        assertTrue(p.vy < 0, "缓冲起跳同样给出向上初速");
    }

    @Test
    void jumpPressedTooEarlyBeforeLandingIsDropped() {
        GameController c = quiet(GameMode.ENDLESS);
        Player p = c.player();
        p.y = 200; // 离地很高，缓冲窗口内不可能落地
        p.prevY = p.y;
        p.vy = 0;
        p.onGround = false;
        p.coyoteFrames = 0;

        c.input().setJump(true);
        c.stepFrame();
        c.input().setJump(false);
        for (int i = 0; i < GameConfig.JUMP_BUFFER_FRAMES + 2; i++) {
            c.stepFrame();
            assertFalse(c.snapshot().justJumped(), "缓冲过期后落地不应自动起跳");
        }
        assertEquals(0, p.jumpBufferFrames, "缓冲应在窗口耗尽后归零");
    }

    // ===================== 顿帧 + 震屏（单人） =====================

    @Test
    void stompFreezesLogicForHitstopFramesThenResumes() {
        GameController c = quiet(GameMode.TIMED);
        Player p = c.player();
        p.x = 384;
        p.y = 460;
        p.onGround = false;
        p.vy = 10;
        Bat bat = new Bat(384, 510, 1);
        c.addEnemyNow(bat);

        c.stepFrame(); // 踩踏命中这一帧
        assertEquals(1, c.state().getStomps());
        assertEquals(GameConfig.SHAKE_FRAMES, c.snapshot().shakeFrames(), "命中当帧满幅震屏");
        long frameAtHit = c.snapshot().frameIndex();
        int yAtHit = p.y;

        for (int i = 0; i < GameConfig.STOMP_HITSTOP_FRAMES; i++) {
            c.stepFrame();
            assertEquals(frameAtHit, c.snapshot().frameIndex(), "顿帧期间逻辑帧号不前进");
            assertEquals(yAtHit, p.y, "顿帧期间角色定格在命中位置");
            assertEquals(GameConfig.SHAKE_FRAMES - 1 - i, c.snapshot().shakeFrames(), "震屏在顿帧期间照常衰减");
        }

        c.stepFrame();
        assertEquals(frameAtHit + 1, c.snapshot().frameIndex(), "顿帧结束后恢复推进");
        assertTrue(p.y < yAtHit, "恢复后按踩踏弹起速度上升");
    }

    @Test
    void takingDamageShakesScreenWithoutFreezingLogic() {
        GameController c = quiet(GameMode.TIMED);
        Player p = c.player();
        p.x = 200;
        p.y = GameConfig.GROUND_TOP - Player.HEIGHT;
        p.onGround = true;
        c.addEnemyNow(new Bat(200, p.y + 20, 1));

        c.stepFrame();
        assertEquals(GameConfig.SHAKE_FRAMES, c.snapshot().shakeFrames(), "受击当帧触发震屏");
        long frameAtHit = c.snapshot().frameIndex();
        c.stepFrame();
        assertEquals(frameAtHit + 1, c.snapshot().frameIndex(), "受击不冻结逻辑");
        assertEquals(GameConfig.SHAKE_FRAMES - 1, c.snapshot().shakeFrames());
    }

    @Test
    void shakeDecaysToZeroAndNeverGoesNegative() {
        GameController c = quiet(GameMode.TIMED);
        for (int i = 0; i < GameConfig.SHAKE_FRAMES + 5; i++) {
            c.stepFrame();
            assertTrue(c.snapshot().shakeFrames() >= 0, "震屏帧数不应为负");
        }
        assertEquals(0, c.snapshot().shakeFrames(), "没有触发源时震屏恒为 0");
    }

    // ===================== 双人模式（共用同一套 Player 手感状态） =====================

    @Test
    void coopJumpBufferFiresOnLanding() {
        CoopController c = new CoopController(CoopCatalog.level(1));
        Player yan = c.player(0);
        yan.x = 56;
        yan.y = GameConfig.GROUND_TOP - Player.HEIGHT - 20;
        yan.prevY = yan.y;
        yan.vy = 8;
        yan.onGround = false;
        yan.coyoteFrames = 0;

        c.input(0).setJump(true);
        c.stepFrame();
        assertFalse(c.snapshot().p1().justJumped(), "空中按下当帧不起跳");
        c.input(0).setJump(false);

        boolean jumped = false;
        for (int i = 0; i < GameConfig.JUMP_BUFFER_FRAMES; i++) {
            c.stepFrame();
            if (c.snapshot().p1().justJumped()) {
                jumped = true;
                break;
            }
        }
        assertTrue(jumped, "双人模式落地后同样靠跳跃缓冲自动起跳");
    }

    @Test
    void coopDamageShakesScreen() {
        CoopController c = new CoopController(CoopCatalog.level(1));
        Player shuang = c.player(1);
        shuang.x = 300; // 第 1 关熔岩池 235..395：霜踩进异属性池
        shuang.y = GameConfig.GROUND_TOP - Player.HEIGHT;
        shuang.prevY = shuang.y;
        shuang.vx = 0;
        shuang.vy = 0;
        shuang.onGround = true;

        c.stepFrame();
        assertEquals(2, c.lives(), "霜应扣 1 颗共享爱心");
        assertEquals(GameConfig.SHAKE_FRAMES, c.snapshot().shakeFrames(), "受伤当帧满幅震屏");
        c.stepFrame();
        assertEquals(GameConfig.SHAKE_FRAMES - 1, c.snapshot().shakeFrames(), "震屏逐帧衰减");
    }

    // ===================== 辅助 =====================

    private static GameController quiet(GameMode mode) {
        GameController c = new GameController(mode, null, new Random(5));
        c.state().sprites().removeIf(s -> s instanceof Ball || s instanceof Enemy);
        return c;
    }
}
