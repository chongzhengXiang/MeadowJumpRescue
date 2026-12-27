package mygame.view;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.awt.Graphics2D;
import java.awt.image.BufferedImage;
import mygame.controller.ExploreController;
import mygame.controller.ExploreSnapshot;
import mygame.model.ExploreCatalog;
import mygame.model.Player;
import org.junit.jupiter.api.Test;

/**
 * 探索闯关视图冒烟测试：宽世界场景与 HUD 离屏渲染不抛异常，相机滚动后画面确实变化。
 */
class ExploreViewTest {

    @Test
    void rendererDrawsWideSceneAndHudWithoutError() {
        ExploreController c = new ExploreController(ExploreCatalog.level(1));
        BufferedImage img = new BufferedImage(800, 600, BufferedImage.TYPE_INT_ARGB);
        Graphics2D g = img.createGraphics();
        try {
            ExploreRenderer.draw(g, c.snapshot());
            ExploreRenderer.drawScene(g, c.snapshot());
            // 空快照不画、不抛异常
            assertDoesNotThrow(() -> ExploreRenderer.draw(g, null));
            assertDoesNotThrow(() -> ExploreRenderer.drawScene(g, null));
            long before = opaquePixels(img);
            assertTrue(before > 800 * 600 / 2, "应画出完整场景画面");
        } finally {
            g.dispose();
        }
    }

    @Test
    void scrollingCameraChangesTheRenderedFrame() {
        ExploreController c = new ExploreController(ExploreCatalog.level(1));
        BufferedImage first = new BufferedImage(800, 600, BufferedImage.TYPE_INT_ARGB);
        Graphics2D g1 = first.createGraphics();
        try {
            ExploreRenderer.drawScene(g1, c.snapshot());
        } finally {
            g1.dispose();
        }
        // 把玩家挪到第二屏并跑一帧：相机应滚动，画面应完全不同
        Player p = c.player();
        p.x = 900;
        p.y = 492;
        c.stepFrame();
        ExploreSnapshot moved = c.snapshot();
        assertTrue(moved.camX() > 0, "玩家进入第二屏后相机应滚动");
        BufferedImage second = new BufferedImage(800, 600, BufferedImage.TYPE_INT_ARGB);
        Graphics2D g2 = second.createGraphics();
        try {
            ExploreRenderer.drawScene(g2, moved);
        } finally {
            g2.dispose();
        }
        assertNotEquals(diffPixels(first, second), 0, "相机滚动后两帧画面应不同");
    }

    @Test
    void minimapShowsPureBlackFogUntilAreaIsExplored() {
        ExploreController c = new ExploreController(ExploreCatalog.level(1));
        BufferedImage startImg = renderHud(c.snapshot());
        // 第二屏中部（世界 1200,300）对应的小地图像素在开局应纯黑（未探索）
        int mx = ExploreRenderer.MAP_X
                + (int) Math.round(1200 * ExploreRenderer.MAP_W / 1600.0);
        int my = ExploreRenderer.MAP_Y
                + (int) Math.round(300 * ExploreRenderer.MAP_H / 600.0);
        assertEquals(0xFF000000, startImg.getRGB(mx, my), "未探索区域的小地图应为纯黑");
        // 第一屏中部（世界 300,300）已探索，应画成深蓝底而不是纯黑
        int lx = ExploreRenderer.MAP_X
                + (int) Math.round(300 * ExploreRenderer.MAP_W / 1600.0);
        int ly = ExploreRenderer.MAP_Y
                + (int) Math.round(300 * ExploreRenderer.MAP_H / 600.0);
        assertNotEquals(0xFF000000, startImg.getRGB(lx, ly), "已探索区域应点亮");

        // 走到世界最右侧：原未探索像素被点亮
        c.input().setRight(true);
        for (int i = 0; i < 1200; i++) {
            c.stepFrame();
        }
        assertEquals(100, c.snapshot().fog().percent());
        BufferedImage endImg = renderHud(c.snapshot());
        assertNotEquals(0xFF000000, endImg.getRGB(mx, my), "探索过的区域应从小地图黑雾中显现");
    }

    private static BufferedImage renderHud(ExploreSnapshot snap) {
        BufferedImage img = new BufferedImage(800, 600, BufferedImage.TYPE_INT_ARGB);
        Graphics2D g = img.createGraphics();
        try {
            ExploreRenderer.draw(g, snap);
        } finally {
            g.dispose();
        }
        return img;
    }

    private static long opaquePixels(BufferedImage img) {
        long n = 0;
        for (int y = 0; y < img.getHeight(); y++) {
            for (int x = 0; x < img.getWidth(); x++) {
                if ((img.getRGB(x, y) >>> 24) != 0) {
                    n++;
                }
            }
        }
        return n;
    }

    private static long diffPixels(BufferedImage a, BufferedImage b) {
        long n = 0;
        for (int y = 0; y < a.getHeight(); y++) {
            for (int x = 0; x < a.getWidth(); x++) {
                if (a.getRGB(x, y) != b.getRGB(x, y)) {
                    n++;
                }
            }
        }
        return n;
    }
}
