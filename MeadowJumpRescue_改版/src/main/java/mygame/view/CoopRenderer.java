package mygame.view;

import java.awt.Color;
import java.awt.Font;
import java.awt.FontMetrics;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.geom.AffineTransform;
import mygame.controller.CoopSnapshot;
import mygame.model.CoopCatalog;
import mygame.model.CoopElement;
import mygame.model.CoopLevel;
import mygame.model.Player;
import mygame.view.scene.SceneTheme;
import mygame.view.scene.Scenes;

/**
 * 双人闯关画面绘制（视图层）：场景底图、元素池、吊桥与压力板、双出口门、晶石与护符、
 * 两名角色与元素粒子、以及顶部 HUD。
 *
 * <p>与单人模式的 {@code GameRenderer} 分开，互不影响。静态底图（背景 + 地面 + 静态平台）
 * 复用 {@code Scenes.paintCustomBase} 的离屏缓存；其余元素每帧按快照帧号做确定性动画
 * （帧号停住时水面、气泡、晶石浮动全部静止，暂停 / 结算浮层垫底不会残留）。</p>
 */
public final class CoopRenderer {

    // ===================== 配色 =====================
    /** 火 / 熔岩池：描边 / 深底 / 池体 / 亮面 / 奶白高光。 */
    private static final int[] FIRE_POOL = {0x4A1208, 0xB52A12, 0xFF5A1E, 0xFFA62E, 0xFFF0B8};
    /** 水 / 清泉池：描边 / 深底 / 池体 / 亮面 / 奶白高光。 */
    private static final int[] WATER_POOL = {0x06223E, 0x0F5AA0, 0x2AA0F5, 0x86D8FF, 0xEAF8FF};

    /** 幽灵残影的不透明度（0..1）。 */
    private static final float GHOST_ALPHA = 0.34f;

    private static final int FIRE_CRY_DARK = 0x8A1A10;
    private static final int FIRE_CRY = 0xFF4A32;
    private static final int FIRE_CRY_HI = 0xFFB0A0;
    private static final int FIRE_CRY_PALE = 0xFFF0E8;
    private static final int WATER_CRY_DARK = 0x0F3E7A;
    private static final int WATER_CRY = 0x2FA8FF;
    private static final int WATER_CRY_HI = 0xB8EBFF;
    private static final int WATER_CRY_PALE = 0xF0FBFF;

    private static final int BRIDGE_OUTLINE = 0x2A1C14;
    private static final int BRIDGE_BODY = 0x8E5E3A;
    private static final int BRIDGE_TOP = 0xC28A55;
    private static final int BRIDGE_HI = 0xE8B878;
    private static final int BRIDGE_DARK = 0x5E3A22;

    private static final int PLATE_OUTLINE = 0x0C141E;
    private static final int PLATE_BODY = 0x5C6E82;
    private static final int PLATE_TOP = 0xA9BCCE;
    private static final int PLATE_ON_BODY = 0xC69228;
    private static final int PLATE_ON_TOP = 0xFFE066;

    private static final int FIRE_DOOR_OUTLINE = 0x5A1608;
    private static final int FIRE_DOOR_BODY = 0xC7361C;
    private static final int FIRE_DOOR_TRIM = 0xFF7A3A;
    private static final int FIRE_DOOR_INNER = 0x2A0E0A;
    private static final int FIRE_DOOR_LIT = 0xFFD08A;
    private static final int WATER_DOOR_OUTLINE = 0x0C2A56;
    private static final int WATER_DOOR_BODY = 0x1E62C4;
    private static final int WATER_DOOR_TRIM = 0x5FC0FF;
    private static final int WATER_DOOR_INNER = 0x081A34;
    private static final int WATER_DOOR_LIT = 0xD6F2FF;

    private static final int CHARM_OUTLINE = 0x6A4A12;
    private static final int CHARM_BODY = 0xF2C94C;
    private static final int CHARM_HI = 0xFFF1A8;
    private static final int CHARM_PALE = 0xFFFDF0;

    private static final int HUD_FIRE = 0xFF9A5C;
    private static final int HUD_WATER = 0x7FD4FF;
    private static final int HUD_GOLD = 0xFFE066;
    private static final int HUD_MUTED = 0xBFD3E6;

    private static final Font FONT_HUD = new Font("Microsoft YaHei", Font.BOLD, 15);
    private static final Font FONT_SMALL = new Font("Microsoft YaHei", Font.PLAIN, 12);

    private CoopRenderer() {
        throw new AssertionError("CoopRenderer is a utility class");
    }

    // ===================== 对外入口 =====================

    /** 画场景 + HUD。 */
    public static void draw(Graphics2D g, CoopSnapshot snap) {
        if (snap == null) {
            return;
        }
        drawScene(g, snap);
        drawHud(g, snap);
    }

    /** 只画场景（供过关 / 失败浮层把游戏画面垫在底下）。 */
    public static void drawScene(Graphics2D g, CoopSnapshot snap) {
        if (snap == null) {
            return;
        }
        CoopLevel level = CoopCatalog.level(snap.levelNumber());
        SceneTheme scene = Scenes.byId(level.sceneId());
        long frame = snap.frameIndex();
        g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_OFF);
        // 震屏：整幅场景按剩余帧数偏移若干像素；HUD 在 draw() 里另画，不跟着抖
        AffineTransform shakeSaved = ScreenShake.push(g, frame, snap.shakeFrames());

        // 静态底图：场景主题 + 地面 + 静态平台（离屏缓存）
        Scenes.paintCustomBase(g, scene, level.number(), level.platforms());

        // 元素池 → 机关引导线 → 吊桥 → 压力板 → 出口门 → 晶石 / 护符 → 角色
        drawPools(g, level, frame);
        drawTethers(g, level, snap, frame);
        drawBridges(g, level, snap, frame);
        drawPlates(g, level, snap, frame);
        drawDoors(g, level, snap, frame);
        drawCrystals(g, snap, frame);
        drawCharm(g, level, snap, frame);
        drawPlayers(g, snap, frame);

        // 场景自带动效与收尾层
        Scenes.paintAir(g, scene, frame);
        Scenes.paintForeground(g, scene, frame);
        Scenes.paintVignette(g);
        g.setTransform(shakeSaved);
    }

    // ===================== 元素池 =====================

    private static void drawPools(Graphics2D g, CoopLevel level, long frame) {
        for (CoopLevel.Pool pool : level.pools()) {
            drawPool(g, pool, frame);
        }
    }

    private static void drawPool(Graphics2D g, CoopLevel.Pool pool, long frame) {
        int x = pool.x();
        int y = pool.y();
        int w = pool.width();
        int h = pool.height();
        int[] p = pool.element() == CoopElement.FIRE ? FIRE_POOL : WATER_POOL;

        // 向上扩散的柔光（3 层）
        for (int k = 3; k >= 1; k--) {
            g.setColor(col(p[3], 10 + (3 - k) * 10));
            g.fillRect(x - k * 4, y - k * 4, w + k * 8, h + k * 2);
        }
        // 2px 描边 + 池体 + 池底深色
        g.setColor(new Color(p[0]));
        g.fillRect(x - 2, y - 2, w + 4, h + 4);
        g.setColor(new Color(p[2]));
        g.fillRect(x, y, w, h);
        g.setColor(new Color(p[1]));
        g.fillRect(x, y + h - 6, w, 6);

        // 顶部波动亮面：按 4px 一段的像素波，随时间左右推移
        for (int i = 0; i < w; i += 4) {
            double wave = Math.sin(i * 0.09 + frame * 0.14) * 1.6 + 1.6;
            int th = 2 + (int) Math.round(wave);
            g.setColor(new Color(p[3]));
            g.fillRect(x + i, y, Math.min(4, w - i), th);
            if (wave > 2.2) {
                g.setColor(new Color(p[4]));
                g.fillRect(x + i, y, Math.min(2, w - i), 1);
            }
        }
        // 一道横向流光
        int hlW = Math.min(14, Math.max(4, w / 8));
        int hlX = x + 2 + (int) ((frame * 1.3) % Math.max(1, w - hlW - 4));
        g.setColor(col(p[4], 170));
        g.fillRect(hlX, y + 4, hlW, 2);

        // 气泡：确定性上升循环
        for (int k = 0; k < 3; k++) {
            int cycle = 54;
            int bx = x + 6 + (int) (((k * 53L + 17) % Math.max(1, w - 14)));
            double t = ((frame + k * 17L) % cycle) / (double) cycle;
            int by = y + h - 4 - (int) (t * (h - 6));
            g.setColor(col(p[4], (int) (210 * (1 - t * 0.6))));
            g.fillRect(bx, by, 2, 2);
        }
    }

    // ===================== 机关联动线 / 吊桥 / 压力板 =====================

    /** 压力板到所控吊桥的像素虚线（压住时金色更亮，未被压住时暗淡），帮助玩家看懂联动关系。 */
    private static void drawTethers(Graphics2D g, CoopLevel level, CoopSnapshot snap, long frame) {
        for (int j = 0; j < level.plates().size(); j++) {
            CoopLevel.Plate pl = level.plates().get(j);
            int k = pl.bridgeIndex();
            if (k < 0 || k >= level.bridges().size()) {
                continue;
            }
            CoopLevel.Bridge b = level.bridges().get(k);
            boolean pressed = snap.platePressed(j);
            int x0 = pl.x() + pl.width() / 2;
            int y0 = pl.y() - 14;
            int x1 = b.x() + b.width() / 2;
            int y1 = b.y() + 5;
            double dx = x1 - x0;
            double dy = y1 - y0;
            double dist = Math.hypot(dx, dy);
            int steps = Math.max(2, (int) (dist / 14));
            int rgb = pressed ? HUD_GOLD : 0x9FB3C8;
            int alpha = pressed ? 190 : 80;
            for (int s = 1; s < steps; s++) {
                if (((s + frame / 8) & 1) != 0) {
                    continue;
                }
                int px = (int) Math.round(x0 + dx * s / steps);
                int py = (int) Math.round(y0 + dy * s / steps);
                g.setColor(col(rgb, alpha));
                g.fillRect(px - 1, py - 1, 2, 2);
            }
        }
    }

    private static void drawBridges(Graphics2D g, CoopLevel level, CoopSnapshot snap, long frame) {
        for (int k = 0; k < level.bridges().size(); k++) {
            CoopLevel.Bridge b = level.bridges().get(k);
            boolean up = snap.bridgeUp(k);
            if (up) {
                // 升起：实体木桥（描边 + 桥面 + 顶缘高光 + 木板缝 + 两端支座 + 柔和金光）
                for (int i = 2; i >= 1; i--) {
                    g.setColor(col(HUD_GOLD, 16));
                    g.fillRect(b.x() - i * 4, b.y() - i * 4, b.width() + i * 8, b.height() + i * 6);
                }
                g.setColor(new Color(BRIDGE_OUTLINE));
                g.fillRect(b.x() - 2, b.y() - 2, b.width() + 4, b.height() + 4);
                g.setColor(new Color(BRIDGE_BODY));
                g.fillRect(b.x(), b.y(), b.width(), b.height());
                g.setColor(new Color(BRIDGE_TOP));
                g.fillRect(b.x(), b.y(), b.width(), 3);
                g.setColor(new Color(BRIDGE_HI));
                g.fillRect(b.x(), b.y(), b.width(), 1);
                g.setColor(new Color(BRIDGE_DARK));
                for (int sx = b.x() + 14; sx < b.x() + b.width() - 2; sx += 18) {
                    g.fillRect(sx, b.y() + 3, 2, b.height() - 3);
                }
                // 两端支座
                g.setColor(new Color(BRIDGE_OUTLINE));
                g.fillRect(b.x() - 4, b.y() + b.height(), 10, 6);
                g.fillRect(b.x() + b.width() - 6, b.y() + b.height(), 10, 6);
                g.setColor(new Color(BRIDGE_BODY));
                g.fillRect(b.x() - 2, b.y() + b.height(), 6, 4);
                g.fillRect(b.x() + b.width() - 4, b.y() + b.height(), 6, 4);
            } else {
                // 放下：原位只留虚线轮廓与两端锚点，提示“这里会升起一座桥”
                int pulse = 70 + (int) (25 * (Math.sin(frame * 0.08) + 1));
                for (int sx = b.x() + 2; sx < b.x() + b.width() - 6; sx += 14) {
                    g.setColor(col(HUD_GOLD, pulse));
                    g.fillRect(sx, b.y(), 8, 2);
                    g.fillRect(sx + 6, b.y() + b.height() - 2, 8, 2);
                }
                g.setColor(col(0x9FB3C8, 110));
                g.fillRect(b.x() - 4, b.y() + 2, 4, 10);
                g.fillRect(b.x() + b.width(), b.y() + 2, 4, 10);
            }
        }
    }

    private static void drawPlates(Graphics2D g, CoopLevel level, CoopSnapshot snap, long frame) {
        for (int j = 0; j < level.plates().size(); j++) {
            CoopLevel.Plate pl = level.plates().get(j);
            boolean pressed = snap.platePressed(j);
            int x = pl.x();
            int y = pl.y();
            int w = pl.width();
            int slabH = pressed ? 4 : 8;
            int top = y - slabH;

            if (pressed) {
                g.setColor(col(PLATE_ON_TOP, 34));
                g.fillRect(x - 6, top - 4, w + 12, slabH + 10);
            }
            g.setColor(new Color(PLATE_OUTLINE));
            g.fillRect(x - 2, top - 2, w + 4, slabH + 2);
            g.setColor(new Color(pressed ? PLATE_ON_BODY : PLATE_BODY));
            g.fillRect(x, top, w, slabH);
            g.setColor(new Color(pressed ? PLATE_ON_TOP : PLATE_TOP));
            g.fillRect(x, top, w, 2);

            // 板上方的小指示箭头（未压住时暗灰、缓慢闪烁；压住时金色常亮）
            int ax = x + w / 2;
            int ay = top - 18;
            boolean blink = pressed || ((frame / 16) % 2 == 0);
            int arrowRgb = pressed ? PLATE_ON_TOP : 0x8FA3B8;
            g.setColor(col(arrowRgb, blink ? 230 : 90));
            g.fillRect(ax - 2, ay, 4, 6);
            g.fillRect(ax - 6, ay + 5, 12, 2);
            g.fillRect(ax - 4, ay + 7, 8, 2);
            g.fillRect(ax - 2, ay + 9, 4, 2);
        }
    }

    // ===================== 出口门 =====================

    private static void drawDoors(Graphics2D g, CoopLevel level, CoopSnapshot snap, long frame) {
        for (CoopLevel.Door d : level.doors()) {
            int idx = d.element().playerIndex();
            boolean at = idx == 0 ? snap.p1AtDoor() : snap.p2AtDoor();
            drawDoor(g, d, at, frame, idx);
        }
    }

    private static void drawDoor(Graphics2D g, CoopLevel.Door d, boolean atDoor, long frame, int idx) {
        boolean fire = d.element() == CoopElement.FIRE;
        int outline = fire ? FIRE_DOOR_OUTLINE : WATER_DOOR_OUTLINE;
        int body = fire ? FIRE_DOOR_BODY : WATER_DOOR_BODY;
        int trim = fire ? FIRE_DOOR_TRIM : WATER_DOOR_TRIM;
        int inner = fire ? FIRE_DOOR_INNER : WATER_DOOR_INNER;
        int lit = fire ? FIRE_DOOR_LIT : WATER_DOOR_LIT;
        int x = d.x();
        int y = d.y();
        int cx = x + d.width() / 2;

        if (atDoor) {
            // 就位光晕 + 上升的小亮点
            int pulse = 46 + (int) (22 * (Math.sin(frame * 0.18) + 1));
            for (int k = 2; k >= 1; k--) {
                g.setColor(col(trim, pulse / k));
                g.fillRect(x - k * 5, y - k * 5, d.width() + k * 10, d.height() + k * 8);
            }
            for (int k = 0; k < 3; k++) {
                double t = ((frame + k * 13L) % 36) / 36.0;
                int sx = cx - 12 + k * 12;
                int sy = y + 40 - (int) (t * 40);
                g.setColor(col(lit, (int) (230 * (1 - t))));
                g.fillRect(sx, sy, 2, 2);
            }
        }

        // 拱门四层：外描边 → 亮边 → 门体 → 门洞
        doorArch(g, x, y, 0, outline);
        doorArch(g, x, y, 1, trim);
        doorArch(g, x, y, 4, body);
        doorArch(g, x, y, 8, atDoor ? lit : inner);

        // 门洞里的元素徽记：火焰 / 水滴
        int emblem = atDoor ? body : trim;
        g.setColor(new Color(emblem));
        if (fire) {
            g.fillRect(cx - 2, y + 19, 4, 6);
            g.fillRect(cx - 4, y + 24, 8, 4);
            g.fillRect(cx - 2, y + 28, 4, 3);
            g.fillRect(cx - 1, y + 22, 2, 4);
        } else {
            g.fillRect(cx - 2, y + 18, 4, 2);
            g.fillRect(cx - 4, y + 20, 8, 4);
            g.fillRect(cx - 4, y + 24, 8, 4);
            g.fillRect(cx - 2, y + 28, 4, 3);
        }
        // 门框底部小台阶
        g.setColor(new Color(outline));
        g.fillRect(x - 4, y + d.height() - 4, d.width() + 8, 4);
        g.setColor(new Color(atDoor ? trim : body));
        g.fillRect(x - 4, y + d.height() - 4, d.width() + 8, 2);
    }

    /** 按内缩量画拱门的一层：上部三级阶梯拱 + 下部矩形门身。 */
    private static void doorArch(Graphics2D g, int x, int y, int inset, int rgb) {
        int cx = x + CoopLevel.DOOR_WIDTH / 2;
        int w1 = Math.max(2, 16 - inset * 2);
        int w2 = Math.max(2, 28 - inset * 2);
        int w3 = Math.max(2, 36 - inset * 2);
        int w4 = Math.max(2, CoopLevel.DOOR_WIDTH - inset * 2);
        int y0 = y + inset;
        g.setColor(new Color(rgb));
        g.fillRect(cx - w1 / 2, y0, w1, 4);
        g.fillRect(cx - w2 / 2, y0 + 4, w2, 4);
        g.fillRect(cx - w3 / 2, y0 + 8, w3, 4);
        g.fillRect(cx - w4 / 2, y0 + 12, w4, Math.max(2, CoopLevel.DOOR_HEIGHT - inset - 12));
    }

    // ===================== 晶石与护符 =====================

    private static void drawCrystals(Graphics2D g, CoopSnapshot snap, long frame) {
        for (CoopSnapshot.CrystalView cv : snap.crystals()) {
            boolean fire = cv.element() == 0;
            int dark = fire ? FIRE_CRY_DARK : WATER_CRY_DARK;
            int base = fire ? FIRE_CRY : WATER_CRY;
            int hi = fire ? FIRE_CRY_HI : WATER_CRY_HI;
            int pale = fire ? FIRE_CRY_PALE : WATER_CRY_PALE;
            int cx = cv.x() + CoopLevel.CRYSTAL_SIZE / 2;
            int bob = (int) Math.round(Math.sin(frame * 0.08 + cv.x() * 0.05) * 2);
            int cy = cv.y() + CoopLevel.CRYSTAL_SIZE / 2 + bob;
            int pulse = (int) (50 + 30 * (Math.sin(frame * 0.12 + cv.x() * 0.11) + 1) / 2);

            fillDiamond(g, cx, cy, 36, base, pulse);
            drawDiamond(g, cx, cy, 24, dark);
            drawDiamond(g, cx, cy, 20, base);
            // 受光面与小高光
            g.setColor(new Color(hi));
            g.fillRect(cx - 5, cy - 6, 4, 4);
            g.fillRect(cx - 7, cy - 2, 2, 2);
            g.setColor(new Color(pale));
            g.fillRect(cx - 4, cy - 5, 2, 2);
            // 偶发十字星闪
            if (((frame / 6 + cv.x()) % 7) == 0) {
                g.setColor(col(pale, 230));
                g.fillRect(cx + 5, cy - 9, 2, 6);
                g.fillRect(cx + 3, cy - 7, 6, 2);
            }
        }
    }

    private static void drawCharm(Graphics2D g, CoopLevel level, CoopSnapshot snap, long frame) {
        CoopLevel.Charm charm = level.charm();
        if (charm == null || !snap.charmOnField()) {
            return;
        }
        int cx = charm.x() + CoopLevel.CHARM_SIZE / 2;
        int bob = (int) Math.round(Math.sin(frame * 0.09 + 1.7) * 2);
        int cy = charm.y() + CoopLevel.CHARM_SIZE / 2 + bob;
        int pulse = (int) (55 + 35 * (Math.sin(frame * 0.14) + 1) / 2);

        fillDiamond(g, cx, cy, 38, CHARM_BODY, pulse);
        drawDiamond(g, cx, cy, 24, CHARM_OUTLINE);
        drawDiamond(g, cx, cy, 20, CHARM_BODY);
        drawDiamond(g, cx, cy, 10, CHARM_PALE);
        g.setColor(new Color(CHARM_HI));
        g.fillRect(cx - 5, cy - 6, 3, 3);
        // 顶部小挂环
        g.setColor(new Color(CHARM_OUTLINE));
        g.fillRect(cx - 3, cy - 16, 6, 4);
        g.setColor(new Color(CHARM_HI));
        g.fillRect(cx - 1, cy - 15, 2, 2);
    }

    // ===================== 角色 =====================

    private static void drawPlayers(Graphics2D g, CoopSnapshot snap, long frame) {
        // 幽灵回放：本关最佳记录里两名玩家的半透明残影，先画（会被真身盖住）
        for (int i = 0; i < 2; i++) {
            CoopSnapshot.GhostView ghost = snap.ghost(i);
            if (ghost != null) {
                PlayerArt.draw(g, ghost.x(), ghost.y(), Player.Pose.values()[ghost.pose()],
                        ghost.facingLeft(), GHOST_ALPHA, CoopCharacters.of(i), frame);
            }
        }
        for (int i = 0; i < 2; i++) {
            CoopSnapshot.PlayerView pv = snap.player(i);
            Skin skin = CoopCharacters.of(i);
            int[] aura = i == 0 ? FIRE_POOL : WATER_POOL;

            // 地面投影
            if (pv.onGround()) {
                g.setColor(new Color(0, 0, 0, 70));
                g.fillOval(pv.x() - 2, pv.y() + pv.height() - 5, 36, 8);
            }
            // 脚下元素柔光
            g.setColor(col(aura[3], 30));
            g.fillOval(pv.x() - 6, pv.y() + pv.height() - 12, 44, 14);

            float alpha = 1.0f;
            if (pv.invincible() && !pv.flashOn()) {
                alpha = 0.3f;
            }
            PlayerArt.draw(g, pv.x(), pv.y(), Player.Pose.values()[pv.pose()],
                    pv.facingLeft(), alpha, skin, frame);

            // 元素粒子：炎是上升火星，霜是闪烁冰晶
            if (i == 0) {
                for (int k = 0; k < 3; k++) {
                    double t = ((frame + k * 13L) % 40) / 40.0;
                    int ex = pv.x() + 5 + k * 10 + (int) Math.round(Math.sin((frame + k * 20) * 0.11) * 2);
                    int ey = pv.y() + 42 - (int) (t * 30);
                    int a = (int) (230 * (1 - t));
                    if (a > 16) {
                        g.setColor(col(k == 0 ? 0xFFE066 : 0xFF7A2E, a));
                        g.fillRect(ex, ey, 2, 2);
                    }
                }
            } else {
                for (int k = 0; k < 3; k++) {
                    int sx = pv.x() + 2 + k * 12 + (int) Math.round(Math.sin((frame + k * 17) * 0.06) * 2);
                    int sy = pv.y() + 10 + k * 12 + (int) Math.round(Math.sin((frame + k * 23) * 0.09) * 2);
                    boolean twinkle = ((frame / 5 + k * 2) % 4) == 0;
                    g.setColor(col(twinkle ? 0xEAF8FF : 0x86D8FF, twinkle ? 220 : 140));
                    g.fillRect(sx, sy, 2, 2);
                    if (twinkle) {
                        g.setColor(col(0xEAF8FF, 180));
                        g.fillRect(sx - 2, sy, 6, 2);
                        g.fillRect(sx, sy - 2, 2, 6);
                    }
                }
            }

            // 持有护符：头顶浮动小护符
            if (pv.hasCharm()) {
                int cx = pv.x() + 16;
                int cy = pv.y() - 8 + (int) Math.round(Math.sin(frame * 0.1) * 2);
                fillDiamond(g, cx, cy, 20, CHARM_BODY, 60);
                drawDiamond(g, cx, cy, 14, CHARM_OUTLINE);
                drawDiamond(g, cx, cy, 10, CHARM_BODY);
                drawDiamond(g, cx, cy, 4, CHARM_PALE);
            }
        }
    }

    // ===================== HUD =====================

    private static void drawHud(Graphics2D g, CoopSnapshot snap) {
        CoopLevel level = CoopCatalog.level(snap.levelNumber());
        g.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);

        // 左上：模式 + 关卡名
        g.setFont(FONT_HUD);
        g.setColor(Color.WHITE);
        String coopTitle = "双人闯关 · 第 " + level.number() + " 关 · " + level.name();
        g.drawString(coopTitle, 14, 24);
        // 幽灵回放提示：本关有最佳记录时提示玩家场上的半透明残影是"上一局的你们"
        if (snap.ghost1() != null || snap.ghost2() != null) {
            FontMetrics tfm = g.getFontMetrics();
            g.setFont(FONT_SMALL);
            g.setColor(new Color(0x8FD0FF));
            g.drawString("幽灵同屏", 14 + tfm.stringWidth(coopTitle) + 10, 22);
            g.setFont(FONT_HUD);
            g.setColor(Color.WHITE);
        }

        // 左上第二行：两名角色的键位（分色）
        g.setFont(FONT_SMALL);
        String p1Keys = "炎：A/D 移动  W 跳  S 下穿";
        String p2Keys = "霜：←/→ 移动  ↑ 跳  ↓ 下穿";
        g.setColor(new Color(HUD_FIRE));
        g.drawString(p1Keys, 14, 43);
        int w1 = g.getFontMetrics().stringWidth(p1Keys);
        g.setColor(new Color(HUD_WATER));
        g.drawString(p2Keys, 14 + w1 + 14, 43);

        // 左上第三行（限时显示）：关卡提示
        String hint = null;
        if (snap.elapsedMs() < 12_000.0 && !level.hint().isBlank()) {
            hint = level.hint();
        } else if (snap.p1AtDoor() && !snap.p2AtDoor()) {
            hint = "炎已站进红门，等霜到蓝门";
        } else if (snap.p2AtDoor() && !snap.p1AtDoor()) {
            hint = "霜已站进蓝门，等炎到红门";
        }
        if (hint != null) {
            g.setFont(FONT_SMALL);
            g.setColor(new Color(HUD_GOLD));
            drawCentered(g, hint, 400, 66);
        }

        // 中上：红 / 蓝晶石收集进度
        g.setFont(FONT_HUD);
        String fireTxt = snap.redCollected() + "/" + snap.redTotal();
        String waterTxt = snap.blueCollected() + "/" + snap.blueTotal();
        FontMetrics fm = g.getFontMetrics();
        int fw = fm.stringWidth(fireTxt);
        int ww = fm.stringWidth(waterTxt);
        int totalW = 12 + 5 + fw + 20 + 12 + 5 + ww;
        int x0 = 400 - totalW / 2;
        drawDiamond(g, x0 + 6, 19, 12, FIRE_CRY);
        g.setColor(new Color(HUD_FIRE));
        g.drawString(fireTxt, x0 + 17, 24);
        int x2 = x0 + 17 + fw + 20;
        drawDiamond(g, x2 + 6, 19, 12, WATER_CRY);
        g.setColor(new Color(HUD_WATER));
        g.drawString(waterTxt, x2 + 17, 24);

        // 右上：共享爱心
        GameRenderer.drawHearts(g, 786, 26, snap.lives(), snap.initialLives());

        // 右侧：护符状态
        g.setFont(FONT_SMALL);
        if (level.charm() != null) {
            String charmText;
            int rgb;
            if (snap.charmOnField()) {
                charmText = "护符：场上待拾取";
                rgb = 0xFFD24A;
            } else if (snap.charmHolder() == 0) {
                charmText = "护符：炎持有";
                rgb = HUD_FIRE;
            } else if (snap.charmHolder() == 1) {
                charmText = "护符：霜持有";
                rgb = HUD_WATER;
            } else {
                charmText = "护符：已使用";
                rgb = 0x8FA3B8;
            }
            g.setColor(new Color(rgb));
            drawRight(g, charmText, 786, 62);
        }

        g.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_OFF);
    }

    // ===================== 绘制辅助 =====================

    private static Color col(int rgb, int alpha) {
        int a = Math.max(0, Math.min(255, alpha));
        return new Color((rgb >> 16) & 255, (rgb >> 8) & 255, rgb & 255, a);
    }

    /** 像素菱形（2px 一档）：size 为最大宽度。 */
    private static void drawDiamond(Graphics2D g, int cx, int cy, int size, int rgb) {
        int half = Math.max(2, size / 2);
        g.setColor(new Color(rgb));
        for (int dy = -(half - 2); dy <= half - 2; dy += 2) {
            double k = 1.0 - Math.abs(dy) / (double) half;
            int rw = Math.max(2, (int) Math.round(size * k) / 2 * 2);
            g.fillRect(cx - rw / 2, cy + dy - 1, rw, 2);
        }
    }

    private static void fillDiamond(Graphics2D g, int cx, int cy, int size, int rgb, int alpha) {
        int half = Math.max(2, size / 2);
        g.setColor(col(rgb, alpha));
        for (int dy = -(half - 2); dy <= half - 2; dy += 2) {
            double k = 1.0 - Math.abs(dy) / (double) half;
            int rw = Math.max(2, (int) Math.round(size * k) / 2 * 2);
            g.fillRect(cx - rw / 2, cy + dy - 1, rw, 2);
        }
    }

    private static void drawCentered(Graphics2D g, String text, int cx, int baseline) {
        FontMetrics fm = g.getFontMetrics();
        g.drawString(text, cx - fm.stringWidth(text) / 2, baseline);
    }

    private static void drawRight(Graphics2D g, String text, int rightX, int baseline) {
        FontMetrics fm = g.getFontMetrics();
        g.drawString(text, rightX - fm.stringWidth(text), baseline);
    }
}
