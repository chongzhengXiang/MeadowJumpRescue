package mygame.view;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.awt.Graphics2D;
import java.awt.image.BufferedImage;
import java.util.List;
import mygame.controller.ExploreController;
import mygame.controller.ExploreSnapshot;
import mygame.model.ExploreCatalog;
import mygame.model.ExploreLevel;
import mygame.model.GameConfig;
import mygame.model.Player;
import mygame.model.Weapon;
import org.junit.jupiter.api.Test;

/**
 * 探索闯关 C2 可破坏藤蔓墙视图测试：场景藤墙像素（满血 / 裂纹 / 仅剩 1 hp 顶裂 / 破开消失）、
 * HUD 进度与提示位文案及优先级、小地图与全屏图墙标记（仅已亮房间、破后消失）、
 * 第 2 关无钥匙段的统计行与整幅绘制不抛异常。
 */
class ExploreWallViewTest {

    private static final int GROUND = GameConfig.GROUND_TOP;

    // 与 ExploreRenderer 墙 / 地图配色一致的断言用色值
    private static final int WALL_DARK = 0xFF1A2A12;
    private static final int WALL_VINE = 0xFF5E9A3E;
    private static final int WALL_VINE_DARK = 0xFF467A2E;
    private static final int WALL_VINE_HI = 0xFF9ACB55;
    private static final int WALL_LEAF = 0xFFD2E96B;
    private static final int WALL_CRACK = 0xFF0C1408;
    private static final int MAP_UNKNOWN = 0xFF0A121E;
    private static final int MAP_BG = 0xFF14283A;
    private static final int MAP_WALL = 0xFF9ACB55;

    // ===================== 场景像素 =====================

    @Test
    void sceneDrawsIntactCrackedAndBrokenWall() {
        ExploreController c = new ExploreController(arena(300, 3), -1, null, Weapon.SWORD);

        // 满血（hp=3）：左半藤格亮色、右半暗色，墙顶无裂
        BufferedImage intact = renderScene(c.snapshot());
        assertEquals(WALL_VINE, intact.getRGB(324, 280), "满血墙的藤格应画成亮藤绿");
        assertEquals(WALL_VINE_DARK, intact.getRGB(332, 280), "满血墙的藤格应画成暗藤绿");
        assertEquals(WALL_VINE_DARK, intact.getRGB(322, 250), "满血墙顶部不应有裂纹");
        assertEquals(WALL_LEAF, intact.getRGB(302, 238), "墙顶应有一排亮色叶尖");

        // 第一刀：hp 3 → 2，中段出现裂纹与缺口
        swingOnce(c, 300);
        settle(c);
        assertEquals(2, c.snapshot().walls().get(0).hp());
        BufferedImage cracked = renderScene(c.snapshot());
        assertEquals(WALL_CRACK, cracked.getRGB(321, 280), "受损墙应画出主裂纹");
        assertEquals(0xFF0A121E, cracked.getRGB(306, 280), "受损墙应画出缺口");
        assertEquals(WALL_VINE, cracked.getRGB(324, 280), "裂纹之外的藤格仍保留");
        assertEquals(WALL_VINE_DARK, cracked.getRGB(322, 250), "还剩 2 hp 时墙顶不应裂开");

        // 第二刀：hp 2 → 1，裂纹从墙顶裂下来
        swingOnce(c, 300);
        settle(c);
        assertEquals(1, c.snapshot().walls().get(0).hp());
        BufferedImage nearlyBroken = renderScene(c.snapshot());
        assertEquals(WALL_CRACK, nearlyBroken.getRGB(322, 250), "仅剩 1 hp 时墙顶应开裂");

        // 第三刀：破墙，整面墙不再绘制
        swingOnce(c, 300);
        settle(c);
        assertTrue(c.isWallBroken(0));
        assertTrue(c.snapshot().walls().isEmpty());
        BufferedImage broken = renderScene(c.snapshot());
        assertEquals(0, countWallPalette(broken, 300, 242, 347, 539), "破开的墙不应再画任何藤墙像素");
        assertNotEquals(WALL_VINE, broken.getRGB(324, 280));
        assertNotEquals(WALL_CRACK, broken.getRGB(321, 280));
    }

    @Test
    void wallOutsideViewportIsSkippedButStillDrawnWhenCameraReachesIt() {
        // 第 2 关：开局相机在出生点，墙 1（x=1640）在视口外；把玩家挪到墙右侧后墙进入视口
        ExploreController c = new ExploreController(ExploreCatalog.level(2), -1, null, Weapon.SWORD);
        Player p = c.player();
        p.invincibleFrames = 1_000_000;
        BufferedImage start = renderScene(c.snapshot());
        assertEquals(0, countWallPalette(start, 0, 0, 799, 599), "视口外的墙不应被绘制");
        // 挪到房 2 右侧（墙 1 在镜头左侧 → 画进画面）
        p.x = 1900;
        p.y = GROUND - Player.HEIGHT;
        p.onGround = true;
        p.vy = 0;
        for (int i = 0; i < 40; i++) {
            c.stepFrame();
        }
        ExploreSnapshot snap = c.snapshot();
        assertEquals(2, snap.walls().size());
        int wallScreenX = 1640 - snap.camX();
        assertTrue(wallScreenX > 0 && wallScreenX < 800,
                "走到房 2 右侧后墙 1 应在视口内，实际屏幕 x=" + wallScreenX);
        BufferedImage near = renderScene(snap);
        assertTrue(countWallPalette(near, wallScreenX, 236, wallScreenX + 47, 540) > 0,
                "墙进入视口后应被绘制");
    }

    // ===================== HUD 文案 =====================

    @Test
    void hudWallProgressTextOnlyAppearsOnWallLevels() {
        ExploreController level1 = new ExploreController(ExploreCatalog.level(1));
        assertEquals("", ExploreRenderer.wallHudText(level1.snapshot()), "第 1 关没有藤蔓墙，不显示进度");

        ExploreController c = invincibleLevelTwo();
        assertEquals("藤蔓墙 0/2", ExploreRenderer.wallHudText(c.snapshot()));
        assertEquals("", ExploreRenderer.hudHintText(c.snapshot()), "开局没有任何提示");

        // 进入房 2 并破开墙 1（两击）
        pinPlayerAt(c.player(), 1700);
        c.stepFrame();
        swingOnce(c, 1640);
        swingOnce(c, 1640);
        settle(c);
        assertEquals("藤蔓墙 1/2", ExploreRenderer.wallHudText(c.snapshot()));

        // 破开墙 2（三击）
        swingOnce(c, 2140);
        swingOnce(c, 2140);
        swingOnce(c, 2140);
        settle(c);
        assertEquals("藤蔓墙 2/2", ExploreRenderer.wallHudText(c.snapshot()));
        assertTrue(c.snapshot().walls().isEmpty());
    }

    @Test
    void hudHintsShowBlockedThenHitThenBrokenInPriorityOrder() {
        ExploreController c = new ExploreController(arena(300, 2), -1, null, Weapon.SWORD);
        Player p = c.player();

        // 1) 撞墙提示（1.6 秒窗口）
        pinAtWall(p, 300);
        c.input().setRight(true);
        for (int i = 0; i < 30; i++) {
            c.stepFrame();
        }
        c.input().setRight(false);
        assertTrue(c.snapshot().wallBlockedAtMs() >= 0);
        assertEquals("藤蔓墙挡路 —— 按 J 攻击破开", ExploreRenderer.hudHintText(c.snapshot()));
        assertDoesNotThrow(() -> renderHud(c.snapshot()));

        // 等撞墙提示过期（>1.6 秒 ≈ 97 帧）
        for (int i = 0; i < 130; i++) {
            c.stepFrame();
        }
        assertEquals("", ExploreRenderer.hudHintText(c.snapshot()), "撞墙提示过期后应消失");

        // 2) 命中提示（1.2 秒窗口）：撞墙提示已过期，命中提示才轮到显示
        swingOnce(c, 300);
        assertFalse(c.isWallBroken(0));
        assertEquals("藤蔓墙松动了 —— 继续攻击", ExploreRenderer.hudHintText(c.snapshot()));
        assertDoesNotThrow(() -> renderHud(c.snapshot()));
        settle(c);

        // 3) 破墙提示（2 秒窗口）：同一时刻的命中提示让位给破墙提示
        swingOnce(c, 300);
        assertTrue(c.isWallBroken(0));
        assertEquals("藤蔓墙已破开 —— 路通了", ExploreRenderer.hudHintText(c.snapshot()));
        assertDoesNotThrow(() -> renderHud(c.snapshot()));
        settle(c);

        // 破墙提示过期（>2 秒 ≈ 121 帧）后归空
        for (int i = 0; i < 130; i++) {
            c.stepFrame();
        }
        assertEquals("", ExploreRenderer.hudHintText(c.snapshot()));
    }

    @Test
    void gateHintStillWinsOnLevelOne() {
        ExploreController c = new ExploreController(ExploreCatalog.level(1));
        ExploreLevel.KeyGate gate = ExploreCatalog.level(1).gates().get(0);
        Player p = c.player();
        p.x = gate.x() - Player.WIDTH;
        p.y = GROUND - Player.HEIGHT;
        p.onGround = true;
        p.vy = 0;
        c.input().setRight(true);
        for (int i = 0; i < 40; i++) {
            c.stepFrame();
        }
        c.input().setRight(false);
        assertTrue(c.snapshot().gateBlockedAtMs() >= 0);
        assertEquals("藤蔓闸门紧闭 —— 先去找钥匙", ExploreRenderer.hudHintText(c.snapshot()));
        assertDoesNotThrow(() -> renderHud(c.snapshot()));
    }

    // ===================== 小地图 / 全屏图 =====================

    @Test
    void minimapShowsWallMarkerOnlyInRevealedRoomAndHidesBrokenWall() {
        ExploreController c = invincibleLevelTwo();
        int gx1 = ExploreRenderer.MAP_X
                + (int) Math.round(1664 * ExploreRenderer.MAP_W / 2560.0);
        int gx2 = ExploreRenderer.MAP_X
                + (int) Math.round(2164 * ExploreRenderer.MAP_W / 2560.0);
        int gy = ExploreRenderer.MAP_Y
                + (int) Math.round(390 * ExploreRenderer.MAP_H / 600.0);

        // 开局只亮房 1：两面墙都在未探索房间里 → 标记位置仍是空白深底
        BufferedImage start = renderHud(c.snapshot());
        assertEquals(MAP_UNKNOWN, start.getRGB(gx1 - 1, gy), "房 2 未探索时不应画墙 1 标记");
        assertEquals(MAP_UNKNOWN, start.getRGB(gx1 + 1, gy), "房 2 未探索时不应画墙 1 标记");
        assertEquals(MAP_UNKNOWN, start.getRGB(gx2 - 1, gy), "房 3 未探索时不应画墙 2 标记");

        // 走进房 2：墙 1（房 2）显示黄绿双块标记，墙 2（房 3）仍不显示
        pinPlayerAt(c.player(), 1700);
        c.stepFrame();
        BufferedImage revealed = renderHud(c.snapshot());
        assertEquals(MAP_WALL, revealed.getRGB(gx1 - 1, gy), "已亮房间里的墙应画 MAP_WALL 标记");
        assertEquals(MAP_WALL, revealed.getRGB(gx1 + 1, gy), "已亮房间里的墙应画 MAP_WALL 标记");
        assertNotEquals(MAP_WALL, revealed.getRGB(gx1, gy), "双块标记中间应留 1px 缝");
        assertEquals(MAP_UNKNOWN, revealed.getRGB(gx2 - 1, gy), "房 3 未探索时仍不画墙 2 标记");

        // 破开墙 1：标记消失，原位置恢复房 2 底色
        swingOnce(c, 1640);
        swingOnce(c, 1640);
        settle(c);
        assertTrue(c.isWallBroken(0));
        BufferedImage afterBreak = renderHud(c.snapshot());
        assertEquals(MAP_BG, afterBreak.getRGB(gx1 - 1, gy), "破开的墙不应再在小地图上显示标记");
        assertEquals(MAP_BG, afterBreak.getRGB(gx1 + 1, gy), "破开的墙不应再在小地图上显示标记");
    }

    @Test
    void fullMapShowsWallMarkerAndStatWithoutKeySection() {
        ExploreController c = invincibleLevelTwo();
        pinPlayerAt(c.player(), 1700);
        c.stepFrame();
        ExploreSnapshot snap = c.snapshot();
        ExploreLevel level = ExploreCatalog.level(2);

        String stat = ExploreRenderer.fullMapStatText(snap, level);
        assertTrue(stat.contains("已发现 2/4 个区域"), "统计行应含已发现 2/4 个区域: " + stat);
        assertTrue(stat.contains("藤蔓墙 0/2"), "统计行应含藤蔓墙 0/2: " + stat);
        assertFalse(stat.contains("钥匙"), "第 2 关没有钥匙，统计行不应出现钥匙段: " + stat);
        assertTrue(stat.contains("金币"), "统计行仍应含金币: " + stat);

        // 全屏图：房 2 已亮 → 墙 1 放大标记（6×6 双块）；房 3 未亮 → 墙 2 不画
        int gx1 = ExploreRenderer.FULL_MAP_X + (int) Math.round(1664 * ExploreRenderer.FULL_MAP_W / 2560.0);
        int gx2 = ExploreRenderer.FULL_MAP_X + (int) Math.round(2164 * ExploreRenderer.FULL_MAP_W / 2560.0);
        int gy = ExploreRenderer.FULL_MAP_Y + (int) Math.round(390 * ExploreRenderer.FULL_MAP_H / 600.0);
        BufferedImage map = renderFullMap(snap);
        assertEquals(MAP_WALL, map.getRGB(gx1 - 2, gy), "全屏图已亮房间里应画放大墙标记");
        assertEquals(MAP_WALL, map.getRGB(gx1 + 2, gy), "全屏图已亮房间里应画放大墙标记");
        assertEquals(MAP_UNKNOWN, map.getRGB(gx2 - 1, gy), "全屏图未探索房间不画墙标记");

        // 破开墙 1：标记消失，统计行变成 1/2
        swingOnce(c, 1640);
        swingOnce(c, 1640);
        settle(c);
        ExploreSnapshot broken = c.snapshot();
        BufferedImage mapAfter = renderFullMap(broken);
        assertEquals(MAP_BG, mapAfter.getRGB(gx1 - 2, gy), "破墙后全屏图不再画墙标记");
        assertTrue(ExploreRenderer.fullMapStatText(broken, level).contains("藤蔓墙 1/2"));

        // 第 1 关：有钥匙段、没有藤蔓墙段
        ExploreController lv1 = new ExploreController(ExploreCatalog.level(1));
        String stat1 = ExploreRenderer.fullMapStatText(lv1.snapshot(), ExploreCatalog.level(1));
        assertTrue(stat1.contains("钥匙 0/1"), "第 1 关统计行应含钥匙段: " + stat1);
        assertFalse(stat1.contains("藤蔓墙"), "第 1 关统计行不应出现藤蔓墙段: " + stat1);

        // 两面墙全破后统计 2/2，整幅 HUD 绘制不抛异常
        ExploreController full = invincibleLevelTwo();
        swingOnce(full, 1640);
        swingOnce(full, 1640);
        settle(full);
        swingOnce(full, 2140);
        swingOnce(full, 2140);
        swingOnce(full, 2140);
        settle(full);
        assertTrue(full.snapshot().walls().isEmpty());
        assertEquals("藤蔓墙 2/2", ExploreRenderer.wallHudText(full.snapshot()));
        assertTrue(ExploreRenderer.fullMapStatText(full.snapshot(), level).contains("藤蔓墙 2/2"));
        assertDoesNotThrow(() -> renderHud(full.snapshot()));
        assertDoesNotThrow(() -> renderFullMap(full.snapshot()));
    }

    // ===================== 工具 =====================

    /** 1600 宽试验场：一面藤蔓墙（无敌人 / 无检查点）。 */
    private static ExploreLevel arena(int wallX, int wallHp) {
        return new ExploreLevel(1, "藤墙试验场", 1600, 0,
                60, GROUND - Player.HEIGHT,
                List.of(), List.of(), List.of(),
                List.of(), List.of(),
                1560, GROUND - ExploreLevel.GOAL_HEIGHT, 30.0,
                List.of(), List.of(),
                List.of(new ExploreLevel.Room(0, 1600, "全程")),
                List.of(new ExploreLevel.BreakWall(wallX, 240, 48, 300, wallHp)));
    }

    private static ExploreController invincibleLevelTwo() {
        ExploreController c = new ExploreController(ExploreCatalog.level(2), -1, null, Weapon.SWORD);
        c.player().invincibleFrames = 1_000_000;
        return c;
    }

    private static void pinAtWall(Player p, int wallX) {
        p.x = wallX - Player.WIDTH;
        p.y = GROUND - Player.HEIGHT;
        p.onGround = true;
        p.vy = 0;
    }

    private static void pinPlayerAt(Player p, int x) {
        p.x = x;
        p.y = GROUND - Player.HEIGHT;
        p.onGround = true;
        p.vy = 0;
    }

    private static void pressAttack(ExploreController c) {
        c.input().setAttack(true);
        c.stepFrame();
        c.input().setAttack(false);
    }

    /** 贴墙按一次攻击并等到墙确实被命中一次。 */
    private static void swingOnce(ExploreController c, int wallX) {
        int idle = 0;
        while (c.isAttacking() && idle++ < 60) {
            c.stepFrame();
        }
        pinAtWall(c.player(), wallX);
        int hitsBefore = c.wallHits();
        pressAttack(c);
        int guard = 0;
        while (c.wallHits() == hitsBefore && guard++ < 25) {
            pinAtWall(c.player(), wallX);
            c.stepFrame();
        }
        assertEquals(hitsBefore + 1, c.wallHits(), "这一刀应命中藤蔓墙一次");
    }

    /** 走完命中当帧的顿帧与剩余收招（避免后续 stepFrame 落在顿帧早退分支）。 */
    private static void settle(ExploreController c) {
        int settle = 0;
        while (c.isAttacking() && settle++ < 60) {
            c.stepFrame();
        }
    }

    private static BufferedImage renderScene(ExploreSnapshot snap) {
        BufferedImage img = new BufferedImage(800, 600, BufferedImage.TYPE_INT_ARGB);
        Graphics2D g = img.createGraphics();
        try {
            ExploreRenderer.drawScene(g, snap);
        } finally {
            g.dispose();
        }
        return img;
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

    private static int countWallPalette(BufferedImage img, int x0, int y0, int x1, int y1) {
        int n = 0;
        for (int y = y0; y <= y1; y++) {
            for (int x = x0; x <= x1; x++) {
                int rgb = img.getRGB(x, y);
                if (rgb == WALL_VINE || rgb == WALL_VINE_DARK || rgb == WALL_VINE_HI
                        || rgb == WALL_LEAF || rgb == WALL_CRACK) {
                    n++;
                }
            }
        }
        return n;
    }
}
