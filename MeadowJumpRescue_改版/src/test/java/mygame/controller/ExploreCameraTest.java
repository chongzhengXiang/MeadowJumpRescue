package mygame.controller;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.Test;

/**
 * 探索闯关相机死区跟随的纯函数测试：{@link ExploreController#nextCamX(int, int, int)}。
 */
class ExploreCameraTest {

    @Test
    void cameraStaysStillWhilePlayerIsInsideDeadZone() {
        // 屏幕位置 400 在 [1/3, 2/3] 死区内：相机不动
        assertEquals(0, ExploreController.nextCamX(0, 400, 1600));
        assertEquals(120, ExploreController.nextCamX(120, 400 + 120, 1600));
    }

    @Test
    void cameraClampsToZeroOnTheLeft() {
        // 玩家中心 100 < 左死区 266：算出的 camX 为负，夹回 0
        assertEquals(0, ExploreController.nextCamX(0, 100, 1600));
        assertEquals(0, ExploreController.nextCamX(0, 0, 1600));
    }

    @Test
    void cameraPushesRightWhenPlayerCrossesRightDeadZone() {
        // 玩家中心 600，右死区 533：camX = 600 - 533 = 67
        assertEquals(67, ExploreController.nextCamX(0, 600, 1600));
        // 已滚动 67 后玩家中心 700：屏幕位置 633 > 533，继续推到 167
        assertEquals(167, ExploreController.nextCamX(67, 700, 1600));
    }

    @Test
    void cameraClampsToWorldRightEdge() {
        // 世界宽 1600，最大 camX = 800；玩家中心 1560 时算出 1027，夹回 800
        assertEquals(800, ExploreController.nextCamX(700, 1560, 1600));
        assertEquals(800, ExploreController.nextCamX(800, 1590, 1600));
    }

    @Test
    void cameraNeverScrollsInSingleScreenWorld() {
        // 世界宽 800（最大 camX = 0）：任何位置都夹回 0
        assertEquals(0, ExploreController.nextCamX(0, 600, 800));
        assertEquals(0, ExploreController.nextCamX(0, 790, 800));
    }

    @Test
    void cameraFollowsSmoothlyFrameByFrameWhenWalkingRight() {
        int camX = 0;
        int center = 76;
        int prev = camX;
        for (int i = 0; i < 600; i++) {
            center += 4; // 每帧向右走 4px 近似普通速度
            camX = ExploreController.nextCamX(camX, center, 1600);
            // 死区跟随：相机不会比目标推得更远，也不会倒退
            org.junit.jupiter.api.Assertions.assertTrue(camX >= prev);
            org.junit.jupiter.api.Assertions.assertTrue(camX <= Math.max(0, 1600 - 800));
            prev = camX;
        }
        // 走了 2400px 早已到右边缘：相机停在最右 800
        assertEquals(800, camX);
    }
}
