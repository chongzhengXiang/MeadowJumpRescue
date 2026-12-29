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
import mygame.model.ExploreLevel;
import mygame.model.Player;
import org.junit.jupiter.api.Test;

/**
 * 探索闯关视图冒烟测试：宽世界场景与 HUD 离屏渲染不抛异常，相机滚动后画面确实变化；
 * 小地图 / 全屏地图为房间块式迷雾（空白底、已亮房间块、描边、图标、房名、统计与 0.8s 闪边）。
 */
class ExploreViewTest {

    /** 与 ExploreRenderer 房间块配色一致的断言用色值。 */
    private static final int MAP_UNKNOWN = 0xFF0A121E;
    private static final int MAP_BG = 0xFF14283A;
    private static final int MAP_ROOM_EDGE = 0xFF6FA3CC;
    private static final int MAP_GATE = 0xFFFF8A5C;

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
    void minimapShowsRoomBlocksAndUnknownBaseUntilRoomsAreRevealed() {
        ExploreController c = new ExploreController(ExploreCatalog.level(1));
        BufferedImage startImg = renderHud(c.snapshot());
        // 房 2 内（世界 1200,300）开局未探索：空白深底 MAP_UNKNOWN（不再是纯黑）
        int mx = ExploreRenderer.MAP_X + (int) Math.round(1200 * ExploreRenderer.MAP_W / 1600.0);
        int my = ExploreRenderer.MAP_Y + (int) Math.round(300 * ExploreRenderer.MAP_H / 600.0);
        assertEquals(MAP_UNKNOWN, startImg.getRGB(mx, my), "未探索区域应是空白深底");
        // 房 1 内（世界 300,300）：整块 MAP_BG 填充
        int lx = ExploreRenderer.MAP_X + (int) Math.round(300 * ExploreRenderer.MAP_W / 1600.0);
        int ly = ExploreRenderer.MAP_Y + (int) Math.round(300 * ExploreRenderer.MAP_H / 600.0);
        assertEquals(MAP_BG, startImg.getRGB(lx, ly), "已点亮房 1 应整块填 MAP_BG");
        // 房 1 左缘 1px 描边（room1 x0=632, inset=1 → x=633）
        assertEquals(MAP_ROOM_EDGE, startImg.getRGB(ExploreRenderer.MAP_X + 1, 40),
                "已亮房间块应有 1px 浅蓝描边");
        // 房 2 开局无纹理：任意位置都仍是空白底（不画平台线 / 格线）

        // 拾取高台钥匙打开闸门后，从出生点一路走到世界最右侧：房 2 整块点亮（100%）
        var key = ExploreCatalog.level(1).keys().get(0);
        Player p = c.player();
        p.x = key.x();
        p.y = key.y();
        p.vy = 0;
        c.stepFrame();
        p.x = 60;
        p.y = 492;
        p.onGround = true;
        p.vy = 0;
        p.invincibleFrames = 100_000;
        c.input().setRight(true);
        for (int i = 0; i < 1200; i++) {
            c.stepFrame();
        }
        assertEquals(100, c.snapshot().fog().percent());
        BufferedImage endImg = renderHud(c.snapshot());
        assertEquals(MAP_BG, endImg.getRGB(mx, my), "走进房 2 后整块应从空白底变为 MAP_BG");
    }

    @Test
    void fullMapDrawsRoomBlocksNamesIconsAndStats() {
        ExploreController c = new ExploreController(ExploreCatalog.level(1));
        Player p = c.player();
        p.x = 1100;
        p.y = 492;
        p.onGround = true;
        p.invincibleFrames = 100_000;
        c.stepFrame();
        ExploreSnapshot snap = c.snapshot();
        assertTrue(snap.fog().isExplored(7, 1), "走到第二屏前部应已点亮房 2");
        assertEquals(1, snap.revealedRoom(), "刚走进房 2，应记录新点亮房间");

        BufferedImage img = renderFullMap(snap);
        // 已亮房 2 内（世界 900,200 → 地图区 (440,184)）为 MAP_BG 深蓝底
        assertEquals(MAP_BG, img.getRGB(440, 184), "已亮房间块应画成 MAP_BG 深蓝底");
        // 未探索房 3（世界 1500,500 → 地图区 (680,304)）为空白深底
        assertEquals(MAP_UNKNOWN, img.getRGB(680, 304), "未探索区域应为空白深底");
        // 已亮房 2 里的锁闭闸门（世界中心 1204,390 → 地图区 (562,260)）画成橙色锁形标记
        assertEquals(MAP_GATE, img.getRGB(562, 260), "全图应标出已亮房间里的锁闭闸门");

        // 统计行文案：开局房 1 + 刚进房 2 = 已发现 2/3 个区域
        ExploreLevel level = ExploreCatalog.level(1);
        String stat = ExploreRenderer.fullMapStatText(snap, level);
        assertTrue(stat.contains("已发现 2/3 个区域"), "统计行应含已发现房间数: " + stat);
        assertTrue(stat.contains("探索 80%"), "统计行应含探索百分比: " + stat);

        // 房名像素：已亮房 2 顶部（y 110..123，避开描边与图标）有文字像素；未探索房 3 顶部整片空白
        assertTrue(countNonBgPixels(img, 340, 110, 588, 123) > 0, "已亮房 2 顶部应显示房间名");
        for (int y = 110; y <= 123; y++) {
            for (int x = 640; x <= 715; x++) {
                assertEquals(MAP_UNKNOWN, img.getRGB(x, y), "未探索房 3 不应显示房名或图标 (" + x + "," + y + ")");
            }
        }

        // 新点亮房 2 描边闪边：刚点亮时顶边是亮色（MAP_ROOM_FLASH 渐变），超过 0.8s 后恢复 MAP_ROOM_EDGE
        int topEdgeRed = (img.getRGB(400, 106) >> 16) & 0xFF;
        assertTrue(topEdgeRed > 150, "新点亮房间描边应为亮色闪边，实际红通道=" + topEdgeRed);
        for (int i = 0; i < 60; i++) { // 60 帧 ≈ 1000ms > 800ms
            c.stepFrame();
        }
        BufferedImage settled = renderFullMap(c.snapshot());
        assertEquals(MAP_ROOM_EDGE, settled.getRGB(400, 106), "闪边 0.8s 后描边应恢复 MAP_ROOM_EDGE");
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

    private static BufferedImage renderFullMap(ExploreSnapshot snap) {
        BufferedImage img = new BufferedImage(800, 600, BufferedImage.TYPE_INT_ARGB);
        Graphics2D g = img.createGraphics();
        try {
            ExploreRenderer.draw(g, snap);
            ExploreRenderer.drawFullMap(g, snap);
        } finally {
            g.dispose();
        }
        return img;
    }

    private static int countNonBgPixels(BufferedImage img, int x0, int y0, int x1, int y1) {
        int n = 0;
        for (int y = y0; y <= y1; y++) {
            for (int x = x0; x <= x1; x++) {
                if (img.getRGB(x, y) != MAP_BG) {
                    n++;
                }
            }
        }
        return n;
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
