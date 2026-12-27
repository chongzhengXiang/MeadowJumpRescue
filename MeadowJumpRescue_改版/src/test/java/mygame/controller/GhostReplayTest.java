package mygame.controller;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;
import mygame.model.Ball;
import mygame.model.Bat;
import mygame.model.CoopCatalog;
import mygame.model.Enemy;
import mygame.model.GameConfig;
import mygame.model.GameMode;
import mygame.model.GhostTrace;
import mygame.model.Player;
import org.junit.jupiter.api.Test;

/**
 * 幽灵回放的录制与回放对齐测试（无界面手动跑帧）：
 * 录制的轨迹必须与帧号一一对应，顿帧 / 结算重发不能插入重复帧，回放按帧号取采样并在轨迹结束后停止。
 */
class GhostReplayTest {

    private static GameController quiet(GameMode mode) {
        GameController c = new GameController(mode, null, new Random(11));
        c.state().sprites().removeIf(s -> s instanceof Ball || s instanceof Enemy);
        return c;
    }

    // ===================== 录制 =====================

    @Test
    void recordsOneSamplePerFrameMatchingPublishedPlayerView() {
        GameController c = quiet(GameMode.ENDLESS);
        List<FrameSnapshot> seen = new ArrayList<>();
        seen.add(c.snapshot());
        c.input().setRight(true);
        for (int i = 0; i < 40; i++) {
            if (i == 10) {
                c.input().setJump(true);
            }
            if (i == 12) {
                c.input().setJump(false);
            }
            c.stepFrame();
            seen.add(c.snapshot());
        }
        GhostTrace trace = c.ghostTrace();
        assertEquals(seen.size(), trace.frames(), "第 0 帧到第 40 帧共 41 条采样");
        for (int k = 0; k < seen.size(); k++) {
            FrameSnapshot.PlayerView pv = seen.get(k).player();
            GhostTrace.Sample s = trace.at(k);
            assertNotNull(s, "第 " + k + " 帧应有采样");
            assertEquals(pv.x(), s.x(), "第 " + k + " 帧 x 对齐");
            assertEquals(pv.y(), s.y(), "第 " + k + " 帧 y 对齐");
            assertEquals(pv.pose(), s.pose(), "第 " + k + " 帧姿态对齐");
            assertEquals(pv.facingLeft(), s.facingLeft(), "第 " + k + " 帧朝向对齐");
            assertEquals(k, seen.get(k).frameIndex());
        }
    }

    @Test
    void hitstopAndGameOverRepublishDoNotInsertDuplicateFrames() {
        GameController c = quiet(GameMode.TIMED);
        Player p = c.player();
        p.x = 384;
        p.y = 460;
        p.onGround = false;
        p.vy = 10;
        c.addEnemyNow(new Bat(384, 510, 1));
        c.stepFrame(); // 踩踏命中，进入顿帧
        for (int i = 0; i < GameConfig.STOMP_HITSTOP_FRAMES + 3; i++) {
            c.stepFrame(); // 顿帧重发 + 恢复推进
        }
        long frameIndex = c.snapshot().frameIndex();
        assertEquals(frameIndex + 1, c.ghostTrace().frames(),
                "轨迹长度 = 帧号 + 1：顿帧期间重发的同一帧不能重复记录");
    }

    // ===================== 回放 =====================

    @Test
    void ghostViewFollowsTraceByFrameIndexAndStopsWhenTraceEnds() {
        GameController c = quiet(GameMode.ENDLESS);
        GhostTrace trace = GhostTrace.of(List.of(
                new GhostTrace.Sample(100, 492, 0, false),
                new GhostTrace.Sample(104, 492, 1, false),
                new GhostTrace.Sample(108, 488, 2, true)));
        c.setGhost(trace);

        FrameSnapshot s0 = c.snapshot();
        assertNotNull(s0.ghost(), "设置幽灵后首帧快照即带幽灵");
        assertEquals(100, s0.ghost().x());
        assertEquals(0, s0.ghost().pose());
        assertEquals(false, s0.ghost().facingLeft());

        c.stepFrame();
        assertEquals(104, c.snapshot().ghost().x(), "第 1 帧取第 1 条采样");
        assertEquals(1, c.snapshot().ghost().pose());
        c.stepFrame();
        assertEquals(108, c.snapshot().ghost().x(), "第 2 帧取第 2 条采样");
        assertTrue(c.snapshot().ghost().facingLeft());

        c.stepFrame();
        assertNull(c.snapshot().ghost(), "幽灵跑完后不再绘制");
    }

    @Test
    void noGhostWhenTraceIsNullOrEmpty() {
        GameController c = quiet(GameMode.ENDLESS);
        assertNull(c.snapshot().ghost(), "默认没有幽灵");
        c.setGhost(GhostTrace.empty());
        assertNull(c.snapshot().ghost());
        c.setGhost(null);
        assertNull(c.snapshot().ghost());
    }

    @Test
    void ghostDoesNotAffectGameplayOrRecordedTrace() {
        GameController c = quiet(GameMode.ENDLESS);
        GhostTrace trace = GhostTrace.of(List.of(new GhostTrace.Sample(0, 0, 0, false)));
        c.setGhost(trace);
        c.input().setRight(true);
        for (int i = 0; i < 20; i++) {
            c.stepFrame();
        }
        assertEquals(20 + 1, c.ghostTrace().frames(), "幽灵只是旁路绘制，不影响本局录制");
        assertNull(c.snapshot().ghost(), "单帧幽灵在第 1 帧后即消失");
        assertEquals(0, c.state().getCoins());
        assertEquals(0, c.state().getStomps());
    }

    // ===================== 双人模式 =====================

    @Test
    void coopRecordsBothPlayersAndPublishesBothGhosts() {
        CoopController c = new CoopController(CoopCatalog.level(1));
        c.input(0).setRight(true);
        c.input(1).setLeft(true);
        for (int i = 0; i < 30; i++) {
            c.stepFrame();
        }
        long frameIndex = c.snapshot().frameIndex();
        assertEquals(frameIndex + 1, c.ghostTrace(0).frames());
        assertEquals(frameIndex + 1, c.ghostTrace(1).frames());
        assertEquals(c.player(0).x, c.ghostTrace(0).at(frameIndex).x(), "炎的位置对齐");
        assertEquals(c.player(1).x, c.ghostTrace(1).at(frameIndex).x(), "霜的位置对齐");

        // 把刚录下来的轨迹当成下一局的幽灵喂回去：应逐帧对上
        GhostTrace p1 = c.ghostTrace(0);
        GhostTrace p2 = c.ghostTrace(1);
        CoopController next = new CoopController(CoopCatalog.level(1));
        next.setGhosts(p1, p2);
        assertNotNull(next.snapshot().ghost(0), "开局首帧即带幽灵");
        assertEquals(p1.at(0).x(), next.snapshot().ghost(0).x());
        assertEquals(p2.at(0).x(), next.snapshot().ghost(1).x());
        for (int i = 1; i <= 5; i++) {
            next.stepFrame();
            assertEquals(p1.at(i).x(), next.snapshot().ghost(0).x());
            assertEquals(p2.at(i).x(), next.snapshot().ghost(1).x());
        }
    }

    @Test
    void coopGhostIsOptionalPerPlayerAndStopsAtTraceEnd() {
        CoopController c = new CoopController(CoopCatalog.level(1));
        GhostTrace onlyP1 = GhostTrace.of(List.of(new GhostTrace.Sample(50, 492, 0, false)));
        c.setGhosts(onlyP1, null);
        assertNotNull(c.snapshot().ghost(0));
        assertNull(c.snapshot().ghost(1), "只设置炎时霜不画幽灵");
        c.stepFrame();
        assertNull(c.snapshot().ghost(0), "轨迹结束后停止绘制");
    }
}
