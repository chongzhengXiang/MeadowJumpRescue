package mygame.controller;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Random;
import mygame.model.Ball;
import mygame.model.Enemy;
import mygame.model.GameMode;
import org.junit.jupiter.api.Test;

/**
 * 快照事件位 justJumped / justLanded：只给视图层放起跳 / 落地音效用，不改变玩法。
 */
class GameControllerEventTest {

    private static GameController quietController() {
        GameController c = new GameController(GameMode.ENDLESS, null, new Random(7));
        c.state().sprites().removeIf(s -> s instanceof Ball || s instanceof Enemy);
        return c;
    }

    @Test
    void jumpPokesExactlyOnceOnTheFramePlayerLeavesGround() {
        GameController c = quietController();
        assertFalse(c.snapshot().justJumped(), "初始快照不应有起跳信号");

        c.input().setJump(true);
        c.stepFrame();
        assertTrue(c.snapshot().justJumped(), "按下跳跃并离地的这一帧应为 true");
        assertFalse(c.player().onGround);

        c.stepFrame();
        assertFalse(c.snapshot().justJumped(), "空中按住跳跃键不应重复触发");
        assertEquals(0, c.state().getStomps());
    }

    @Test
    void jumpPressedInAirDoesNotPoke() {
        GameController c = quietController();
        c.input().setJump(true);
        c.stepFrame();
        assertTrue(c.snapshot().justJumped());
        c.input().setJump(false);
        c.stepFrame();
        c.stepFrame();
        c.input().setJump(true); // 空中再按一次：无二段跳，也不应有起跳信号
        c.stepFrame();
        assertFalse(c.snapshot().justJumped());
    }

    @Test
    void landingAfterAJumpPokesExactlyOnce() {
        GameController c = quietController();
        c.input().setJump(true);
        c.stepFrame();
        c.input().setJump(false);

        int landFrame = -1;
        for (int i = 0; i < 180; i++) {
            c.stepFrame();
            if (c.snapshot().justLanded()) {
                landFrame = i;
                assertTrue(c.player().onGround, "justLanded 当帧玩家应在地面");
                break;
            }
        }
        assertTrue(landFrame >= 0, "跳起后应在 3 秒内落地并给出 justLanded 信号");
        c.stepFrame();
        assertFalse(c.snapshot().justLanded(), "落地信号只应出现一帧");
    }

    @Test
    void walkingOnGroundNeverPokesJumpOrLand() {
        GameController c = quietController();
        for (int i = 0; i < 30; i++) {
            c.input().setRight(true);
            c.stepFrame();
            assertFalse(c.snapshot().justJumped());
            assertFalse(c.snapshot().justLanded());
        }
    }
}
