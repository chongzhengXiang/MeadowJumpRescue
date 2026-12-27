package mygame.view;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.awt.Graphics2D;
import java.awt.image.BufferedImage;
import mygame.controller.CoopController;
import mygame.controller.CoopSnapshot;
import mygame.model.CoopCatalog;
import mygame.model.Player;
import org.junit.jupiter.api.Test;

/**
 * 双人闯关视图冒烟测试：专属造型不混入换肤商店，像素绘制与整屏渲染不抛异常且有实际内容。
 * 同时覆盖 {@link CoopCharacters} 的静态初始化（色板键重复等问题会在这里直接暴露）。
 */
class CoopViewTest {

    @Test
    void coopCharactersAreDedicatedAndKeptOutOfTheSkinShop() {
        Skin yan = CoopCharacters.of(0);
        Skin shuang = CoopCharacters.of(1);
        assertEquals("炎", yan.name());
        assertEquals("霜", shuang.name());
        assertEquals(yan, CoopCharacters.of(0));
        assertEquals(shuang, CoopCharacters.of(1));
        assertNotEquals(yan.id(), shuang.id());
        assertTrue(yan.hasOverlay(), "炎应有火焰短发 / 额带 / 腰带配件层");
        assertTrue(shuang.hasOverlay(), "霜应有蝴蝶结 / 双马尾 / 裙摆配件层");
        assertFalse(Skins.ALL.contains(yan), "双人专属造型不应出现在换肤页");
        assertFalse(Skins.ALL.contains(shuang), "双人专属造型不应出现在换肤页");
    }

    @Test
    void playerArtDrawsBothCoopSkinsWithoutError() {
        BufferedImage img = new BufferedImage(240, 120, BufferedImage.TYPE_INT_ARGB);
        Graphics2D g = img.createGraphics();
        try {
            for (int i = 0; i < 2; i++) {
                for (Player.Pose pose : Player.Pose.values()) {
                    PlayerArt.draw(g, 20 + i * 60, 20, pose, false, 1f, CoopCharacters.of(i), 17L);
                    PlayerArt.draw(g, 20 + i * 60, 20, pose, true, 1f, CoopCharacters.of(i), 25L);
                }
            }
        } finally {
            g.dispose();
        }
        assertTrue(countOpaque(img) > 500, "两名角色都应画出可见像素");
    }

    @Test
    void rendererDrawsFullSceneAndHudFromLiveSnapshots() {
        CoopController c = new CoopController(CoopCatalog.level(1));
        BufferedImage img = new BufferedImage(800, 600, BufferedImage.TYPE_INT_ARGB);
        Graphics2D g = img.createGraphics();
        try {
            CoopRenderer.draw(g, c.snapshot());
            // 驱动到“压力板压住 + 桥升起 + 晶石/护符已拾取 + 一人就位”的中间态再画一帧
            Player yan = c.player(0);
            Player shuang = c.player(1);
            place(yan, 64, 408);
            c.stepFrame();
            place(yan, 112, 408);
            c.stepFrame();
            place(yan, 160, 492);
            c.stepFrame();
            place(shuang, 300, 408);
            c.stepFrame();
            CoopSnapshot mid = c.snapshot();
            assertTrue(mid.bridgeUp(0));
            assertTrue(mid.platePressed(0));
            CoopRenderer.draw(g, mid);
            // 仅垫底场景（过关 / 失败浮层用）
            CoopRenderer.drawScene(g, mid);
            // 空快照不画、不抛异常
            CoopRenderer.draw(g, null);
            CoopRenderer.drawScene(g, null);
        } finally {
            g.dispose();
        }
        assertTrue(countOpaque(img) > 400_000, "整屏 800×600 应几乎全部被场景铺满");
    }

    @Test
    void allLevelsRenderOffscreenWithHud() {
        BufferedImage img = new BufferedImage(800, 600, BufferedImage.TYPE_INT_ARGB);
        for (int n = 1; n <= CoopCatalog.LEVEL_COUNT; n++) {
            CoopController c = new CoopController(CoopCatalog.level(n));
            Graphics2D g = img.createGraphics();
            try {
                CoopRenderer.draw(g, c.snapshot());
            } finally {
                g.dispose();
            }
            // 填满整屏（场景底图 + HUD 都画出来了）
            assertTrue(countOpaque(img) > 400_000, "第 " + n + " 关应画出完整场景");
            for (int y = 0; y < img.getHeight(); y++) {
                for (int x = 0; x < img.getWidth(); x++) {
                    img.setRGB(x, y, 0);
                }
            }
        }
    }

    private static void place(Player p, int x, int y) {
        p.x = x;
        p.y = y;
        p.prevY = y;
        p.vx = 0;
        p.vy = 0;
        p.onGround = true;
    }

    private static int countOpaque(BufferedImage img) {
        int n = 0;
        for (int y = 0; y < img.getHeight(); y++) {
            for (int x = 0; x < img.getWidth(); x++) {
                if ((img.getRGB(x, y) >>> 24) != 0) {
                    n++;
                }
            }
        }
        return n;
    }
}
