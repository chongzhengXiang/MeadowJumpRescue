package mygame.controller;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import mygame.model.CoopCatalog;
import mygame.model.CoopElement;
import mygame.model.GameState.Outcome;
import mygame.model.Player;
import org.junit.jupiter.api.Test;

/**
 * 双人闯关控制器无界面跑帧测试：直接调用 {@link CoopController#stepFrame()} 推进，不启动线程，结果可重复。
 *
 * <p>几何全部取自 {@link CoopCatalog} 第 1 关「初遇熔岩」的手工坐标：
 * 熔岩池 235..395、水池 455..610、压力板 L 160..216、压力板 R 620..676、
 * 红门 664..704、蓝门 716..756、出口平台顶 450、左上小平台顶 456、桥 0 226..400 @456、桥 1 450..614 @456。</p>
 */
class CoopControllerTest {

    private static CoopController controller() {
        return new CoopController(CoopCatalog.level(1));
    }

    private static void frames(CoopController c, int n) {
        for (int i = 0; i < n; i++) {
            c.stepFrame();
        }
    }

    /** 把角色放到指定位置并让它站稳（碰撞盒左上角坐标）。 */
    private static void place(Player p, int x, int y, boolean onGround) {
        p.x = x;
        p.y = y;
        p.prevY = y;
        p.vx = 0;
        p.vy = 0;
        p.onGround = onGround;
    }

    // ===================== 初始状态 =====================

    @Test
    void freshControllerPublishesInitialSnapshot() {
        CoopController c = controller();
        CoopSnapshot s = c.snapshot();
        assertEquals(1, s.levelNumber());
        assertEquals(0, s.frameIndex());
        assertEquals(0.0, s.elapsedMs());
        assertEquals(3, s.lives());
        assertEquals(3, s.initialLives());
        assertEquals(2, s.redTotal());
        assertEquals(2, s.blueTotal());
        assertEquals(4, s.crystalsTotal());
        assertEquals(0, s.crystalsCollected());
        assertEquals(4, s.crystals().size());
        assertTrue(s.charmOnField());
        assertEquals(-1, s.charmHolder());
        assertEquals(0, s.plateMask());
        assertEquals(0, s.bridgeMask());
        assertFalse(s.p1AtDoor());
        assertFalse(s.p2AtDoor());
        assertEquals(Outcome.NONE, s.outcome());
        assertEquals(Outcome.NONE, c.outcome());
        assertEquals(56, s.p1().x());
        assertEquals(492, s.p1().y());
        assertTrue(s.p1().onGround());
        assertEquals(96, s.p2().x());
        assertEquals(492, s.p2().y());
        assertTrue(s.p2().onGround());
        assertFalse(c.isRunning(), "未 start() 时不应有逻辑帧线程");
        assertEquals(0, c.framesStepped());
    }

    @Test
    void rejectsNullLevelAndBadPlayerIndex() {
        assertThrows(IllegalArgumentException.class, () -> new CoopController(null));
        CoopController c = controller();
        assertThrows(IllegalArgumentException.class, () -> c.input(2));
        assertThrows(IllegalArgumentException.class, () -> c.input(-1));
        assertThrows(IllegalArgumentException.class, () -> c.player(2));
        assertEquals(CoopCatalog.level(1), CoopController.firstLevel());
        assertEquals(CoopCatalog.level(1), c.level());
    }

    // ===================== 移动与跳跃 =====================

    @Test
    void fireMovesRightAndWaterMovesLeftIndependently() {
        CoopController c = controller();
        c.input(0).setRight(true);
        c.input(1).setLeft(true);
        frames(c, 20);
        assertTrue(c.player(0).x > 56 + 20, "炎应向右移动");
        assertTrue(c.player(1).x < 96 - 20, "霜应向左移动");
        assertEquals(20, c.framesStepped());
        assertEquals(20 * 1000.0 / 60.0, c.snapshot().elapsedMs(), 0.001);
    }

    @Test
    void jumpSetsVelocityAndOnlyCountsOnThePressEdge() {
        CoopController c = controller();
        c.input(0).setJump(true);
        c.input(0).setJump(true); // 按住时的重复按键不产生第二次边沿
        c.stepFrame();
        assertTrue(c.snapshot().p1().justJumped());
        assertTrue(c.player(0).vy < 0);
        frames(c, 10);
        assertFalse(c.snapshot().p1().justJumped(), "起跳标记只亮一帧");
    }

    @Test
    void bothPlayersCanJumpInTheSameFrame() {
        CoopController c = controller();
        c.input(0).setJump(true);
        c.input(1).setJump(true);
        c.stepFrame();
        assertTrue(c.snapshot().p1().justJumped());
        assertTrue(c.snapshot().p2().justJumped());
        assertTrue(c.player(0).vy < 0);
        assertTrue(c.player(1).vy < 0);
    }

    // ===================== 元素池 =====================

    @Test
    void oppositeElementPoolHurtsAndRespawns() {
        CoopController c = controller();
        Player shuang = c.player(1);
        place(shuang, 300, 492, true); // 霜踩进熔岩池 235..395
        c.stepFrame();
        assertEquals(2, c.lives());
        assertEquals(96, shuang.x);
        assertEquals(492, shuang.y);
        assertTrue(shuang.isInvincible());
        assertTrue(c.snapshot().p2().invincible());
        assertEquals(Outcome.NONE, c.outcome());
    }

    @Test
    void sameElementPoolIsSafeForBothCharacters() {
        CoopController c = controller();
        Player yan = c.player(0);
        Player shuang = c.player(1);
        place(yan, 300, 492, true);   // 炎在熔岩池里
        place(shuang, 500, 492, true); // 霜在水池里
        c.stepFrame();
        assertEquals(3, c.lives());
        assertEquals(300, yan.x);
        assertEquals(500, shuang.x);
        assertFalse(yan.isInvincible());
        assertFalse(shuang.isInvincible());
    }

    @Test
    void invincibleFramesPreventRepeatedDamage() {
        CoopController c = controller();
        Player shuang = c.player(1);
        place(shuang, 300, 492, true);
        c.stepFrame();
        assertEquals(2, c.lives());
        assertTrue(shuang.isInvincible());
        // 刚复活无敌期内再次放入熔岩池：不扣心
        place(shuang, 300, 492, true);
        c.stepFrame();
        assertEquals(2, c.lives());
        assertEquals(300, shuang.x, "无敌期内既不应该受伤也不应该被送回出生点");
    }

    // ===================== 护符 =====================

    @Test
    void charmHolderIsProtectedOnceOnAnyDamage() {
        CoopController c = controller();
        Player yan = c.player(0);
        place(yan, 112, 408, true); // 左上小平台顶 456，护符 112..132 @426..446
        c.stepFrame();
        assertFalse(c.snapshot().charmOnField());
        assertEquals(0, c.snapshot().charmHolder());
        assertTrue(c.snapshot().p1().hasCharm());
        // 炎踩进水池：护符抵消伤害 → 不扣心、回出生点
        place(yan, 500, 492, true);
        c.stepFrame();
        assertEquals(3, c.lives());
        assertEquals(56, yan.x);
        assertEquals(492, yan.y);
        assertEquals(-1, c.snapshot().charmHolder());
        assertFalse(c.snapshot().p1().hasCharm());
        // 护符已消耗：再来一次就要扣心了
        place(yan, 500, 492, true);
        yan.invincibleFrames = 0;
        c.stepFrame();
        assertEquals(2, c.lives());
    }

    @Test
    void charmProtectsOnlyItsHolder() {
        CoopController c = controller();
        Player yan = c.player(0);
        Player shuang = c.player(1);
        place(shuang, 112, 408, true); // 霜拿到护符
        c.stepFrame();
        assertEquals(1, c.snapshot().charmHolder());
        place(yan, 500, 492, true); // 炎没有护符就踩水池
        c.stepFrame();
        assertEquals(2, c.lives());
        assertEquals(56, yan.x);
        assertEquals(1, c.snapshot().charmHolder(), "护符仍在霜身上");
    }

    // ===================== 晶石 =====================

    @Test
    void blueCrystalOnlyWaterCanPickUp() {
        CoopController c = controller();
        Player yan = c.player(0);
        Player shuang = c.player(1);
        place(yan, 414, 492, true); // 中间岛蓝晶石 @414..434
        c.stepFrame();
        assertEquals(0, c.snapshot().blueCollected());
        assertEquals(4, c.snapshot().crystals().size(), "炎碰蓝晶石不应拾取");
        place(shuang, 414, 492, true);
        c.stepFrame();
        assertEquals(1, c.snapshot().blueCollected());
        assertEquals(0, c.snapshot().redCollected());
        assertEquals(3, c.snapshot().crystals().size());
    }

    @Test
    void redCrystalOnlyFireCanPickUp() {
        CoopController c = controller();
        Player yan = c.player(0);
        Player shuang = c.player(1);
        place(shuang, 64, 408, true); // 左上小平台红晶石 @64..84，y 420..440
        c.stepFrame();
        assertEquals(0, c.snapshot().redCollected());
        assertEquals(4, c.snapshot().crystals().size());
        place(yan, 64, 408, true);
        c.stepFrame();
        assertEquals(1, c.snapshot().redCollected());
        assertEquals(1, c.snapshot().collectedOf(CoopElement.FIRE.playerIndex()));
        assertEquals(3, c.snapshot().crystals().size());
    }

    // ===================== 压力板与吊桥 =====================

    @Test
    void platePressRaisesItsOwnBridgeAndReleaseLowersIt() {
        CoopController c = controller();
        Player yan = c.player(0);
        assertFalse(c.snapshot().bridgeUp(0));
        place(yan, 160, 492, true); // 压力板 L 160..216
        c.stepFrame();
        assertTrue(c.snapshot().platePressed(0));
        assertFalse(c.snapshot().platePressed(1));
        assertTrue(c.snapshot().bridgeUp(0));
        assertFalse(c.snapshot().bridgeUp(1));
        place(yan, 100, 492, true); // 离开压力板
        c.stepFrame();
        assertFalse(c.snapshot().platePressed(0));
        assertFalse(c.snapshot().bridgeUp(0));
    }

    @Test
    void raisedBridgeWorksAsOneWayPlatform() {
        CoopController c = controller();
        Player yan = c.player(0);
        Player shuang = c.player(1);
        place(yan, 160, 492, true); // 炎踩住压力板 L → 桥 0 升起
        c.stepFrame();
        place(shuang, 250, 380, false); // 霜从桥 0 上方落下（桥面 456）
        frames(c, 40);
        assertEquals(408, shuang.y, "应停在桥面顶 456 - 角色高 48");
        assertTrue(shuang.onGround);
        assertEquals(250, shuang.x);
    }

    @Test
    void bridgeLowersWhenNobodyHoldsThePlate() {
        CoopController c = controller();
        Player yan = c.player(0);
        Player shuang = c.player(1);
        place(yan, 160, 492, true);
        c.stepFrame();
        place(shuang, 250, 408, true); // 站在升起的桥面上
        c.stepFrame();
        assertTrue(shuang.onGround);
        assertEquals(408, shuang.y);
        place(yan, 100, 492, true); // 炎离开压力板 → 桥 0 放下
        c.stepFrame();
        assertFalse(c.snapshot().bridgeUp(0));
        frames(c, 2);
        assertFalse(shuang.onGround, "桥放下后不再有支撑");
        frames(c, 8);
        assertTrue(shuang.y > 408, "霜应向下坠落");
    }

    @Test
    void standingOnBridgeDoesNotCountAsPlate() {
        CoopController c = controller();
        Player yan = c.player(0);
        Player shuang = c.player(1);
        place(yan, 160, 492, true);
        c.stepFrame();
        place(shuang, 250, 408, true);
        c.stepFrame();
        // 只有炎压着板 0；桥上有人不影响
        assertTrue(c.snapshot().platePressed(0));
        assertTrue(c.snapshot().bridgeUp(0));
        assertFalse(c.snapshot().platePressed(1));
    }

    // ===================== 出口门与过关 =====================

    @Test
    void bothPlayersInTheirOwnDoorsClearTheLevel() {
        CoopController c = controller();
        Player yan = c.player(0);
        Player shuang = c.player(1);
        place(yan, 672, 402, true); // 红门 664..704，中心 688
        c.stepFrame();
        assertTrue(c.snapshot().p1AtDoor());
        assertFalse(c.snapshot().p2AtDoor());
        assertEquals(Outcome.NONE, c.outcome(), "只有一人就位不算过关");
        place(shuang, 716, 402, true); // 蓝门 716..756，中心 732
        c.stepFrame();
        assertTrue(c.snapshot().p1AtDoor());
        assertTrue(c.snapshot().p2AtDoor());
        assertEquals(Outcome.CLEARED, c.outcome());
        assertEquals(Outcome.CLEARED, c.snapshot().outcome());
        assertTrue(c.snapshot().p1().onGround(), "应稳稳站在出口平台上");
    }

    @Test
    void standingInTheWrongDoorDoesNotCount() {
        CoopController c = controller();
        Player yan = c.player(0);
        Player shuang = c.player(1);
        place(yan, 672, 402, true);    // 炎在红门（正确）
        place(shuang, 664, 402, true); // 霜也站进红门（不是她的蓝门）
        c.stepFrame();
        assertTrue(c.snapshot().p1AtDoor());
        assertFalse(c.snapshot().p2AtDoor());
        assertEquals(Outcome.NONE, c.outcome());
    }

    @Test
    void afterClearFurtherFramesAreFrozen() {
        CoopController c = controller();
        place(c.player(0), 672, 402, true);
        place(c.player(1), 716, 402, true);
        c.stepFrame();
        assertEquals(Outcome.CLEARED, c.outcome());
        long frame = c.framesStepped();
        double elapsed = c.snapshot().elapsedMs();
        frames(c, 5);
        assertEquals(frame, c.framesStepped());
        assertEquals(elapsed, c.snapshot().elapsedMs());
    }

    // ===================== 失败 =====================

    @Test
    void losingAllSharedLivesFailsAndDoesNotCarryOn() {
        CoopController c = controller();
        Player shuang = c.player(1);
        for (int hit = 1; hit <= 3; hit++) {
            place(shuang, 300, 492, true);
            shuang.invincibleFrames = 0;
            c.stepFrame();
            if (hit < 3) {
                assertEquals(3 - hit, c.lives());
                assertEquals(Outcome.NONE, c.outcome());
                assertEquals(96, shuang.x, "扣心后回出生点");
            }
        }
        assertEquals(0, c.lives());
        assertEquals(Outcome.FAILED, c.outcome());
        assertEquals(Outcome.FAILED, c.snapshot().outcome());
        long frame = c.framesStepped();
        c.stepFrame();
        assertEquals(frame, c.framesStepped());
    }
}
