package mygame.view;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.awt.Graphics2D;
import java.awt.image.BufferedImage;
import java.util.List;
import mygame.controller.ExploreController;
import mygame.controller.ExploreSnapshot;
import mygame.model.Enemy;
import mygame.model.EnemyKind;
import mygame.model.ExploreLevel;
import mygame.model.GameConfig;
import mygame.model.Player;
import mygame.model.Slime;
import mygame.model.Weapon;
import org.junit.jupiter.api.Test;

/**
 * 探索闯关武器渲染测试（D 阶段）：HUD 武器文案、短刃弧光 / 长枪枪杆 / 短弓与箭矢 / 命中星爆的
 * 像素绘制（直接对 {@link WeaponArt} 在透明画布上断言精确颜色，避开场景叠色干扰），
 * 以及整套武器绘制在所有攻击阶段不抛异常、空箭袋提示与星爆 12 帧消失。
 */
class ExploreWeaponViewTest {

    private static final int GROUND = GameConfig.GROUND_TOP;
    private static final int STEEL = 0xFFC9D9E8;
    private static final int STEEL_HI = 0xFFF4FBFF;
    private static final int FEATHER = 0xFFE05555;
    private static final int WHITE = 0xFFFFFFFF;
    private static final int WOOD = 0xFFA9713A;
    private static final int WOOD_HI = 0xFFD8A05E;

    private static ExploreLevel openArena() {
        return new ExploreLevel(1, "渲染测试", 1600, 0,
                60, GROUND - Player.HEIGHT,
                List.of(), List.of(), List.of(), List.of(), List.of(),
                1560, 0, 30.0);
    }

    private static ExploreController controller(ExploreLevel level, Weapon weapon) {
        return new ExploreController(level, -1, null, weapon);
    }

    private static void pressAttack(ExploreController c) {
        c.input().setAttack(true);
        c.stepFrame();
        c.input().setAttack(false);
    }

    private static BufferedImage layer() {
        return new BufferedImage(800, 600, BufferedImage.TYPE_INT_ARGB);
    }

    private static int countColor(BufferedImage img, int x0, int y0, int x1, int y1, int argb) {
        int n = 0;
        for (int y = Math.max(0, y0); y <= Math.min(img.getHeight() - 1, y1); y++) {
            for (int x = Math.max(0, x0); x <= Math.min(img.getWidth() - 1, x1); x++) {
                if (img.getRGB(x, y) == argb) {
                    n++;
                }
            }
        }
        return n;
    }

    private static int countAlpha(BufferedImage img) {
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

    private static int countAnyColor(BufferedImage img, int x0, int y0, int x1, int y1, int... argbs) {
        int n = 0;
        for (int y = Math.max(0, y0); y <= Math.min(img.getHeight() - 1, y1); y++) {
            for (int x = Math.max(0, x0); x <= Math.min(img.getWidth() - 1, x1); x++) {
                int rgb = img.getRGB(x, y);
                for (int a : argbs) {
                    if (rgb == a) {
                        n++;
                        break;
                    }
                }
            }
        }
        return n;
    }

    @Test
    void hudWeaponTextShowsNameAndOnlyBowShowsAmmo() {
        ExploreController sword = controller(openArena(), Weapon.SWORD);
        assertEquals("短刃", ExploreRenderer.weaponHudText(sword.snapshot()));

        ExploreController spear = controller(openArena(), Weapon.SPEAR);
        assertEquals("长枪", ExploreRenderer.weaponHudText(spear.snapshot()));

        ExploreController bow = controller(openArena(), Weapon.BOW);
        assertEquals("短弓 · 箭 12/12", ExploreRenderer.weaponHudText(bow.snapshot()));
        pressAttack(bow);
        int guard = 0;
        while (bow.snapshot().weapon().attackFrame() != Weapon.BOW.startup() && guard++ < 30) {
            bow.stepFrame();
        }
        assertEquals("短弓 · 箭 11/12", ExploreRenderer.weaponHudText(bow.snapshot()));
    }

    @Test
    void swordSlashDrawsWhiteCoreArcOnlyOnActiveFrames() {
        // 命中帧（第 5 帧）：亮白弧芯出现，且朝左时镜像到角色左侧
        BufferedImage activeR = layer();
        Graphics2D g1 = activeR.createGraphics();
        WeaponArt.drawWeapon(g1, new ExploreSnapshot.WeaponView(Weapon.SWORD, 5, 0, 0), 100, 400, false, 0);
        g1.dispose();
        int cx = 116;
        int cy = 426;
        int whiteR = countColor(activeR, cx + 16, cy - 38, cx + 60, cy + 42, WHITE);
        assertTrue(whiteR > 30, "短刃命中帧前方应画出亮白弧芯，白像素=" + whiteR);
        // 弧光只出现在角色前侧（左侧只有少量玩家盒边缘，不应有成片白弧）
        int leftWhite = countColor(activeR, 0, cy - 38, cx - 2, cy + 42, WHITE);
        assertEquals(0, leftWhite, "朝右挥砍不应在角色身后画白弧");

        BufferedImage activeL = layer();
        Graphics2D g2 = activeL.createGraphics();
        WeaponArt.drawWeapon(g2, new ExploreSnapshot.WeaponView(Weapon.SWORD, 5, 0, 0), 500, 400, true, 0);
        g2.dispose();
        int lcx = 516;
        int whiteL = countColor(activeL, lcx - 60, cy - 38, lcx - 16, cy + 42, WHITE);
        assertTrue(whiteL > 30, "朝左挥砍应把白色弧光镜像到左侧，白像素=" + whiteL);
        assertEquals(0, countColor(activeL, lcx + 4, cy - 38, 799, cy + 42, WHITE),
                "朝左挥砍不应在角色右侧画白弧");

        // 前摇帧（第 2 帧）：淡蓝弧光收拢，不应有亮白弧芯
        BufferedImage windup = layer();
        Graphics2D g3 = windup.createGraphics();
        WeaponArt.drawWeapon(g3, new ExploreSnapshot.WeaponView(Weapon.SWORD, 2, 0, 0), 100, 400, false, 0);
        g3.dispose();
        int windupWhite = countColor(windup, cx + 16, cy - 46, cx + 70, cy + 10, WHITE);
        assertTrue(windupWhite < whiteR, "前摇弧光应比命中帧暗（淡蓝收拢），白像素=" + windupWhite);
        assertTrue(countAlpha(windup) > 10, "前摇应画出淡蓝弧光");

        // 待机帧：画出斜握短刃（钢色 + 金色护手）
        BufferedImage idle = layer();
        Graphics2D g4 = idle.createGraphics();
        WeaponArt.drawWeapon(g4, new ExploreSnapshot.WeaponView(Weapon.SWORD, -1, 0, 0), 100, 400, false, 0);
        g4.dispose();
        int steel = countColor(idle, 90, 380, 140, 450, STEEL) + countColor(idle, 90, 380, 140, 450, STEEL_HI);
        assertTrue(steel > 3, "待机应能看见手持短刃（钢色像素=" + steel + "）");
    }

    @Test
    void spearThrustExtendsSteelPoleToFullEightyFourPixels() {
        BufferedImage active = layer();
        Graphics2D g = active.createGraphics();
        WeaponArt.drawWeapon(g, new ExploreSnapshot.WeaponView(Weapon.SPEAR, 9, 0, 0), 100, 400, false, 0);
        g.dispose();
        // 命中帧：长枪从 sx=116 向前完全伸出 84px（枪杆 + 枪尖钢色在 x 116..210 间）
        int steel = countAnyColor(active, 116, 414, 215, 440, STEEL, STEEL_HI);
        assertTrue(steel > 10, "命中帧应在前方伸出金属枪尖与枪杆，钢色像素=" + steel);
        int farSteel = countAnyColor(active, 180, 414, 215, 440, STEEL, STEEL_HI);
        assertTrue(farSteel > 0, "枪尖应伸到前方 84px 处（x≥180），实际=" + farSteel);

        // 前摇最后一帧：回缩（枪尖不应到达 180 之外）
        BufferedImage windup = layer();
        Graphics2D g2 = windup.createGraphics();
        WeaponArt.drawWeapon(g2, new ExploreSnapshot.WeaponView(Weapon.SPEAR, 8, 0, 0), 100, 400, false, 0);
        g2.dispose();
        assertEquals(0, countAnyColor(windup, 185, 414, 220, 440, STEEL, STEEL_HI),
                "前摇回缩时枪尖不应伸到 84px 处");

        // 朝左命中帧：枪尖镜像到左侧
        BufferedImage left = layer();
        Graphics2D g3 = left.createGraphics();
        WeaponArt.drawWeapon(g3, new ExploreSnapshot.WeaponView(Weapon.SPEAR, 9, 0, 0), 500, 400, true, 0);
        g3.dispose();
        int leftSteel = countAnyColor(left, 395, 414, 450, 440, STEEL, STEEL_HI);
        assertTrue(leftSteel > 10, "朝左突刺应把枪杆与枪尖画在左侧，钢色像素=" + leftSteel);

        // 待机：竖持在身侧（钢尖在头顶上方）
        BufferedImage idle = layer();
        Graphics2D g4 = idle.createGraphics();
        WeaponArt.drawWeapon(g4, new ExploreSnapshot.WeaponView(Weapon.SPEAR, -1, 0, 0), 100, 400, false, 0);
        g4.dispose();
        assertTrue(countAnyColor(idle, 118, 380, 140, 420, STEEL, STEEL_HI) > 3, "待机长枪应有金属枪尖");
        assertEquals(0, countAnyColor(idle, 170, 414, 220, 440, STEEL, STEEL_HI), "待机时长枪不应横伸");
    }

    @Test
    void bowDrawsWoodArcAndArrowHasRedFeathers() {
        // 待机弓：木色弓身弧 + 浅色弓弦
        BufferedImage bow = layer();
        Graphics2D g = bow.createGraphics();
        WeaponArt.drawWeapon(g, new ExploreSnapshot.WeaponView(Weapon.BOW, -1, 12, 12), 100, 400, false, 0);
        g.dispose();
        int wood = countAnyColor(bow, 105, 380, 140, 448, WOOD, WOOD_HI);
        assertTrue(wood > 6, "弓身应画出木色像素，实际=" + wood);

        // 前摇拉满：弦后拉并搭箭（出现红色箭羽与木色箭杆）
        BufferedImage drawn = layer();
        Graphics2D g2 = drawn.createGraphics();
        WeaponArt.drawWeapon(g2, new ExploreSnapshot.WeaponView(Weapon.BOW, 6, 12, 12), 100, 400, false, 0);
        g2.dispose();
        assertTrue(countColor(drawn, 90, 390, 150, 436, FEATHER) > 0, "前摇拉满应搭上带红羽的箭");

        // 飞行箭矢：朝右在命中盒内画出红羽 + 钢尖；朝左镜像
        BufferedImage arrowR = layer();
        Graphics2D g3 = arrowR.createGraphics();
        WeaponArt.drawArrow(g3, 200, 300, false);
        g3.dispose();
        assertTrue(countColor(arrowR, 188, 296, 220, 310, FEATHER) > 3, "箭矢应画出红色箭羽");
        assertTrue(countAnyColor(arrowR, 214, 298, 218, 306, STEEL, STEEL_HI) > 0, "箭矢前端应有金属箭头");

        BufferedImage arrowL = layer();
        Graphics2D g4 = arrowL.createGraphics();
        WeaponArt.drawArrow(g4, 500, 300, true);
        g4.dispose();
        assertTrue(countColor(arrowL, 488, 296, 520, 310, FEATHER) > 3, "朝左箭矢也应画在命中盒内（镜像）");
        assertTrue(countAnyColor(arrowL, 498, 298, 502, 306, STEEL, STEEL_HI) > 0, "朝左箭矢的箭头应指向左侧");
    }

    @Test
    void hitFxSparkIsVisibleAtBirthAndGoneAfterTwelveFrames() {
        BufferedImage birth = layer();
        Graphics2D g = birth.createGraphics();
        WeaponArt.drawHitFx(g, new ExploreSnapshot.HitFxView(200, 300, 32, 24, 0, 12, false));
        g.dispose();
        int white = countColor(birth, 180, 280, 252, 344, WHITE);
        assertTrue(white > 6, "星爆出生帧应有纯白星点，白像素=" + white);
        assertTrue(countAlpha(birth) > 30, "星爆出生帧应有明显像素");

        // 中段（第 6 帧）：星点外扩但仍在画
        BufferedImage mid = layer();
        Graphics2D g2 = mid.createGraphics();
        WeaponArt.drawHitFx(g2, new ExploreSnapshot.HitFxView(200, 300, 32, 24, 6, 12, false));
        g2.dispose();
        assertTrue(countAlpha(mid) > 10, "星爆中段仍应可见");

        // 第 12 帧：完全淡出（不绘制任何可见像素）
        BufferedImage end = layer();
        Graphics2D g3 = end.createGraphics();
        WeaponArt.drawHitFx(g3, new ExploreSnapshot.HitFxView(200, 300, 32, 24, 12, 12, false));
        g3.dispose();
        assertEquals(0, countAlpha(end), "星爆 12 帧后应完全消失");
    }

    @Test
    void rendererDrawsAllWeaponsAttackFramesAndEmptyQuiverWithoutError() {
        // 整场景渲染冒烟：三把武器的待机 / 前摇 / 命中 / 收招 + HUD 全部不抛异常
        for (Weapon w : Weapon.values()) {
            ExploreController c = controller(openArena(), w);
            renderHud(c.snapshot());
            pressAttack(c);
            for (int f = 0; f < w.totalFrames() + 1; f++) {
                if (c.snapshot().weapon().attackFrame() >= 0) {
                    renderHud(c.snapshot());
                }
                c.stepFrame();
            }
        }
        // 短弓空箭袋：HUD 文案变成 0/12，提示与 HUD 绘制不抛异常
        ExploreController bow = controller(openArena(), Weapon.BOW);
        for (int shot = 0; shot < 12; shot++) {
            pressAttack(bow);
            int guard = 0;
            while (bow.isAttacking() && guard++ < 40) {
                bow.stepFrame();
            }
        }
        assertEquals("短弓 · 箭 0/12", ExploreRenderer.weaponHudText(bow.snapshot()));
        assertFalse(bow.isAttacking());
        renderHud(bow.snapshot());
    }

    @Test
    void hitFxFromRealHitRendersInSceneAndExpires() {
        ExploreLevel level = new ExploreLevel(1, "渲染测试", 1600, 0,
                60, GROUND - Player.HEIGHT,
                List.of(), List.of(),
                List.of(new ExploreLevel.Section(0, List.of(
                        new ExploreLevel.EnemySpawn(EnemyKind.SLIME, 420, GROUND - Slime.HEIGHT, 1)))),
                List.of(), List.of(),
                1560, 0, 30.0);
        ExploreController c = controller(level, Weapon.SWORD);
        for (int i = 0; i < 45; i++) {
            c.stepFrame();
        }
        Enemy e = c.enemies().stream().filter(x -> x.spawned).findFirst().orElseThrow();
        pressAttack(c);
        for (int i = 0; i < 10 && c.weaponKills() == 0; i++) {
            e.x = 106;
            e.y = GROUND - Slime.HEIGHT;
            e.vy = 0;
            c.stepFrame();
        }
        assertEquals(1, c.weaponKills());
        ExploreSnapshot snap = c.snapshot();
        assertEquals(1, snap.hitFx().size(), "命中当帧快照应有 1 个星爆特效");
        assertEquals(0, snap.hitFx().get(0).ageFrames(), "刚生成的星爆年龄为 0");
        renderHud(snap);
        for (int i = 0; i < 40; i++) {
            c.stepFrame();
        }
        assertTrue(c.snapshot().hitFx().isEmpty(), "星爆 12 帧后应从快照消失");
        assertTrue(c.hitFx().isEmpty());
        renderHud(c.snapshot());
    }

    @Test
    void hitFxExpandsWithProgressAndCrumbsFollowFacing() {
        // 扩散：中后段包围盒明显大于早段（第 3 帧已无白闪矩形，测的是星点 / 碎屑本身）
        int[] b3 = hitFxBounds(200, 300, 32, 24, 3, 12, false);
        int[] b7 = hitFxBounds(200, 300, 32, 24, 7, 12, false);
        int w3 = b3[2] - b3[0] + 1;
        int h3 = b3[3] - b3[1] + 1;
        int w7 = b7[2] - b7[0] + 1;
        int h7 = b7[3] - b7[1] + 1;
        assertTrue(w7 > w3 + 6, "星爆应随进度扩散：早段宽 " + w3 + "，中后段宽 " + w7);
        assertTrue(h7 > h3 + 6, "星爆应随进度扩散：早段高 " + h3 + "，中后段高 " + h7);

        // 碎屑可见且方向随朝向：朝右命中多数碎屑在中心右侧，朝左命中在左侧
        BufferedImage right = hitFxLayer(200, 300, 32, 24, 5, 12, false);
        BufferedImage left = hitFxLayer(200, 300, 32, 24, 5, 12, true);
        int cx = 200 + 16;
        int rightOnRight = countCrumb(right, cx + 1, 799);
        int rightOnLeft = countCrumb(right, 0, cx - 1);
        int leftOnLeft = countCrumb(left, 0, cx - 1);
        int leftOnRight = countCrumb(left, cx + 1, 799);
        assertTrue(rightOnRight + rightOnLeft > 0, "中段应能看到暖橙碎屑");
        assertTrue(rightOnRight > rightOnLeft, "朝右命中时碎屑应更多飞向右侧");
        assertTrue(leftOnLeft > leftOnRight, "朝左命中时碎屑应更多飞向左侧");

        // 确定性：同一输入两次渲染像素数一致
        BufferedImage a = hitFxLayer(200, 300, 32, 24, 6, 12, false);
        BufferedImage b = hitFxLayer(200, 300, 32, 24, 6, 12, false);
        assertEquals(countAlpha(a), countAlpha(b), "碎屑由固定种子生成，两次渲染应一致");
        // 第 12 帧连同碎屑一起完全淡出
        assertEquals(0, countCrumb(hitFxLayer(200, 300, 32, 24, 12, 12, false), 0, 799),
                "碎屑应在 12 帧后完全淡出");
    }

    private static BufferedImage hitFxLayer(int x, int y, int w, int h, int age, int maxAge, boolean facingLeft) {
        BufferedImage img = layer();
        Graphics2D g = img.createGraphics();
        try {
            WeaponArt.drawHitFx(g, new ExploreSnapshot.HitFxView(x, y, w, h, age, maxAge, facingLeft));
        } finally {
            g.dispose();
        }
        return img;
    }

    private static int[] hitFxBounds(int x, int y, int w, int h, int age, int maxAge, boolean facingLeft) {
        BufferedImage img = hitFxLayer(x, y, w, h, age, maxAge, facingLeft);
        int minX = Integer.MAX_VALUE;
        int minY = Integer.MAX_VALUE;
        int maxX = -1;
        int maxY = -1;
        for (int yy = 0; yy < img.getHeight(); yy++) {
            for (int xx = 0; xx < img.getWidth(); xx++) {
                if ((img.getRGB(xx, yy) >>> 24) != 0) {
                    minX = Math.min(minX, xx);
                    minY = Math.min(minY, yy);
                    maxX = Math.max(maxX, xx);
                    maxY = Math.max(maxY, yy);
                }
            }
        }
        return new int[]{minX, minY, maxX, maxY};
    }

    /**
     * 统计 x 在 [minX, maxX] 内的暖橙碎屑像素（alpha>0，RGB 落 0xFFB060 附近；
     * 半透明叠加回读时通道可能有 ±2 舍入，故用范围而不是精确相等）。
     */
    private static int countCrumb(BufferedImage img, int minX, int maxX) {
        int n = 0;
        for (int yy = 0; yy < img.getHeight(); yy++) {
            for (int xx = Math.max(0, minX); xx <= Math.min(img.getWidth() - 1, maxX); xx++) {
                int p = img.getRGB(xx, yy);
                int a = p >>> 24;
                int r = (p >> 16) & 0xFF;
                int g = (p >> 8) & 0xFF;
                int b = p & 0xFF;
                if (a > 0 && r >= 224 && g >= 128 && g <= 220 && b >= 48 && b <= 140) {
                    n++;
                }
            }
        }
        return n;
    }

    private static void renderHud(ExploreSnapshot snap) {
        BufferedImage img = layer();
        Graphics2D g = img.createGraphics();
        try {
            ExploreRenderer.draw(g, snap);
        } finally {
            g.dispose();
        }
    }
}
