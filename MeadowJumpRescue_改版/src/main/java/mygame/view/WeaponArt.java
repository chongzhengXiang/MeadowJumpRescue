package mygame.view;

import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.geom.AffineTransform;
import mygame.controller.ExploreSnapshot;
import mygame.model.Weapon;

/**
 * 探索闯关武器像素绘制（D 阶段，纯代码 2px 逻辑像素，不依赖任何图片资源）。
 *
 * <p>三把武器的表现：</p>
 * <ul>
 *   <li>短刃：待机时斜握在身前；前摇淡蓝小弧在头顶收拢，命中帧亮白满弧（外圈青色辉光），
 *       收招弧光变细变淡并向下扫过；</li>
 *   <li>长枪：待机竖持在身侧；前摇枪杆回缩，命中帧整根伸出 84px（枪尖金属），收招收回；</li>
 *   <li>短弓：待机 / 收招竖持弓身（木色弧 + 浅色弦），前摇弦向后拉满并搭上箭，出箭帧回弹；</li>
 *   <li>箭矢：16×6 命中盒内画箭杆 + 金属箭头 + 红色箭羽 + 6px 前向拖尾（朝左镜像）；</li>
 *   <li>命中星爆：白闪 + 八向像素星点随进度 0.8→1.35 倍扩散、6 粒像素碎屑按朝向飞散并受重力下落，无血花，12 帧内渐隐。</li>
 * </ul>
 *
 * <p>全部绘制使用世界坐标（调用方已 translate 相机与震屏），玩家碰撞盒左上角为 (px, py)，
 * 盒尺寸 32×48（与 {@code Player.WIDTH/HEIGHT} 一致）。</p>
 */
public final class WeaponArt {

    private static final int PLAYER_W = 32;

    // 金属 / 木质 / 特效配色
    private static final Color STEEL_DARK = new Color(0x56708C);
    private static final Color STEEL = new Color(0xC9D9E8);
    private static final Color STEEL_HI = new Color(0xF4FBFF);
    private static final Color GOLD = new Color(0xD9A93A);
    private static final Color GOLD_DARK = new Color(0x8A6620);
    private static final Color GRIP = new Color(0x4A3524);

    private static final Color WOOD_DARK = new Color(0x6E4A22);
    private static final Color WOOD = new Color(0xA9713A);
    private static final Color WOOD_HI = new Color(0xD8A05E);
    private static final Color STRING = new Color(0xE6EEF5);
    private static final Color STRING_DIM = new Color(0xA9BED2);
    private static final Color FEATHER = new Color(0xE05555);
    private static final Color FEATHER_HI = new Color(0xFF9A9A);

    private static final Color SLASH_GLOW = new Color(110, 228, 255, 120);
    private static final Color SLASH_MID = new Color(214, 246, 255, 235);
    private static final Color SLASH_CORE = new Color(255, 255, 255, 255);
    private static final Color WINDUP_BLUE = new Color(140, 205, 235, 170);
    private static final Color RECOVER_BLUE = new Color(160, 220, 245, 200);

    private static final Color SPARK_WHITE = new Color(255, 255, 255, 255);
    private static final Color SPARK_GOLD = new Color(255, 236, 150, 255);
    /** A 阶段：星爆碎屑的暖橙像素（与白 / 金八向星点区分，便于辨识与测试）。 */
    private static final Color SPARK_CRUMB = new Color(255, 176, 96, 255);

    private WeaponArt() {
        throw new AssertionError("WeaponArt is a utility class");
    }

    // ===================== 入口：武器本体 =====================

    /**
     * 在玩家之后绘制当前武器（待机时画持握姿态，攻击中按 attackFrame 画三段动作）。
     *
     * @param g           已平移到世界坐标的画笔
     * @param wv          快照里的武器视图（不可为 null）
     * @param px          玩家碰撞盒左上角世界 x
     * @param py          玩家碰撞盒左上角世界 y
     * @param facingLeft  玩家朝向（攻击中已被控制器锁为起手朝向）
     * @param frameIndex  逻辑帧号（用于星点闪烁）
     */
    public static void drawWeapon(Graphics2D g, ExploreSnapshot.WeaponView wv,
                                  int px, int py, boolean facingLeft, long frameIndex) {
        if (wv == null || wv.weapon() == null) {
            return;
        }
        Weapon w = wv.weapon();
        int f = wv.attackFrame();
        switch (w) {
            case SWORD -> {
                if (f < 0) {
                    drawIdleSword(g, px, py, facingLeft);
                } else {
                    drawSwordSlash(g, w, f, px, py, facingLeft, frameIndex);
                }
            }
            case SPEAR -> {
                if (f < 0) {
                    drawIdleSpear(g, px, py, facingLeft);
                } else {
                    drawSpearThrust(g, w, f, px, py, facingLeft);
                }
            }
            case BOW -> drawBow(g, w, f, px, py, facingLeft, frameIndex);
            default -> {
                // 无其它武器
            }
        }
    }

    // ===================== 短刃 =====================

    /** 待机：斜握短刃（深色描边 + 亮钢刃 + 金护手 + 木柄）。 */
    private static void drawIdleSword(Graphics2D g, int px, int py, boolean facingLeft) {
        int sign = facingLeft ? -1 : 1;
        int handX = px + 16 + sign * 6;
        int handY = py + 30;
        int tipX = handX + sign * 9;
        int tipY = handY - 16;
        line2(g, handX, handY, tipX, tipY, 4, STEEL_DARK);
        line2(g, handX, handY, tipX, tipY, 2, STEEL);
        // 刃尖高光
        g.setColor(STEEL_HI);
        g.fillRect(even(tipX - sign * 2), even(tipY + 2), 2, 2);
        // 护手（垂直于刀身）
        g.setColor(GOLD);
        g.fillRect(even(handX - 3), even(handY - 1), 6, 2);
        g.setColor(GOLD_DARK);
        g.fillRect(even(handX - 3), even(handY + 1), 6, 2);
        // 握柄
        g.setColor(GRIP);
        g.fillRect(even(handX - 1), even(handY + 1), 2, 5);
    }

    private static void drawSwordSlash(Graphics2D g, Weapon w, int f,
                                       int px, int py, boolean facingLeft, long frameIndex) {
        int sign = facingLeft ? -1 : 1;
        int cx = px + 16;
        int cy = py + 26;
        int startup = w.startup();
        int active = w.active();
        int total = w.totalFrames();
        if (f < startup) {
            // 前摇：淡蓝小弧从身后上方收拢到头顶前上方
            double t = (f + 1) / (double) startup;
            double a0 = -1.95 + 0.25 * t;
            double a1 = a0 + 0.30 + 0.50 * t;
            arcBlocks(g, cx, cy, sign, 40 + 4 * t, a0, a1, 2, WINDUP_BLUE);
            arcBlocks(g, cx, cy, sign, 46 + 4 * t, a0 + 0.05, a1 - 0.05, 2,
                    new Color(170, 220, 245, 110));
        } else if (f < startup + active) {
            // 命中帧：亮白满弧 —— 外圈青辉光、中层浅蓝白、内芯纯白
            double a0 = -1.15;
            double a1 = 0.90;
            arcBlocks(g, cx, cy, sign, 52, a0, a1, 2, SLASH_GLOW);
            arcBlocks(g, cx, cy, sign, 46, a0, a1, 4, SLASH_MID);
            arcBlocks(g, cx, cy, sign, 40, a0, a1, 2, SLASH_CORE);
            // 弧尾星点（随帧闪动，位于命中弧前端）
            int k = f - startup;
            double tipA = a1 - 0.10 * k;
            int tx = cx + sign * (int) Math.round(Math.cos(tipA) * 50);
            int ty = cy + (int) Math.round(Math.sin(tipA) * 50);
            boolean bright = ((frameIndex / 2) % 2) == 0;
            g.setColor(bright ? SPARK_WHITE : SPARK_GOLD);
            g.fillRect(even(tx - 2), even(ty - 4), 4, 2);
            g.fillRect(even(tx - 4), even(ty - 2), 2, 4);
            g.fillRect(even(tx), even(ty - 2), 2, 4);
            g.fillRect(even(tx - 2), even(ty), 4, 2);
        } else {
            // 收招：弧光变细变淡，向下扫尾
            double t = (f - startup - active + 1) / (double) Math.max(1, total - startup - active);
            int alpha = (int) Math.round(200 * (1 - t));
            if (alpha > 8) {
                double a0 = 0.05 + 0.55 * t;
                double a1 = 0.85 + 0.20 * t;
                double radius = 46 - 10 * t;
                arcBlocks(g, cx, cy, sign, radius, a0, a1, 2,
                        new Color(190, 230, 250, alpha));
                arcBlocks(g, cx, cy, sign, radius - 4, a0 + 0.05, a1 - 0.08, 2,
                        new Color(210, 240, 255, Math.max(0, alpha - 70)));
            }
        }
    }

    // ===================== 长枪 =====================

    /** 待机：竖持在身侧（2px 木杆 + 金属枪尖）。 */
    private static void drawIdleSpear(Graphics2D g, int px, int py, boolean facingLeft) {
        int x = facingLeft ? px + 2 : px + 28;
        int top = py - 4;
        int bottom = py + 44;
        g.setColor(WOOD_DARK);
        g.fillRect(x, top, 2, bottom - top);
        g.setColor(WOOD_HI);
        g.fillRect(x, top, 2, 2);
        g.setColor(WOOD);
        g.fillRect(x, top + 2, 2, bottom - top - 4);
        // 枪尖（6×8 的金属尖头）
        g.setColor(STEEL_DARK);
        g.fillRect(x - 2, top - 2, 6, 6);
        g.setColor(STEEL);
        g.fillRect(x - 1, top - 4, 4, 6);
        g.setColor(STEEL_HI);
        g.fillRect(x, top - 6, 2, 4);
    }

    private static void drawSpearThrust(Graphics2D g, Weapon w, int f,
                                        int px, int py, boolean facingLeft) {
        int sign = facingLeft ? -1 : 1;
        int sx = px + 16;
        int sy = py + 26;
        int startup = w.startup();
        int active = w.active();
        int total = w.totalFrames();
        int reach;
        if (f < startup) {
            // 前摇：枪杆回缩（前端从 34px 收到 12px）
            double t = (f + 1) / (double) startup;
            reach = (int) Math.round(34 - 22 * t);
        } else if (f < startup + active) {
            // 命中帧：完全伸出 84px
            reach = 84;
        } else {
            // 收招：从 84px 线性收回
            double t = (f - startup - active + 1) / (double) Math.max(1, total - startup - active);
            reach = (int) Math.round(84 * Math.max(0, 1 - t));
        }
        if (reach <= 2) {
            return;
        }
        // 枪杆：从身后 12px 到 reach，2px 粗（上亮下暗）
        int back = 12;
        int shaftLen = reach + back;
        int shaftX = sign > 0 ? sx - back : sx - reach;
        g.setColor(WOOD_DARK);
        g.fillRect(shaftX, sy - 1, shaftLen, 2);
        g.setColor(WOOD_HI);
        g.fillRect(sign > 0 ? sx - back : sx - reach, sy - 1, shaftLen, 1);
        // 握把缠布
        int gripX = sign > 0 ? sx - 6 : sx - 4;
        g.setColor(GRIP);
        g.fillRect(gripX, sy - 2, 8, 4);
        g.setColor(GOLD_DARK);
        g.fillRect(gripX + 1, sy - 2, 1, 4);
        g.fillRect(gripX + 5, sy - 2, 1, 4);
        // 金属枪尖：底 8px 宽过渡到尖端，最多再伸 12px
        int tipLen = Math.min(12, Math.max(4, reach / 6));
        int baseX = sign > 0 ? sx + reach - 2 : sx - reach - 4;
        g.setColor(STEEL_DARK);
        g.fillRect(baseX, sy - 4, 6, 8);
        int midX = sign > 0 ? sx + reach + 4 : sx - reach - 8;
        g.setColor(STEEL);
        g.fillRect(midX, sy - 3, 4, 6);
        int pointX = sign > 0 ? sx + reach + tipLen - 2 : sx - reach - tipLen + 2;
        g.fillRect(pointX, sy - 2, 2, 4);
        g.setColor(STEEL_HI);
        int hiX = sign > 0 ? sx + reach + 2 : sx - reach - 6;
        g.fillRect(hiX, sy - 3, 2, 2);
    }

    // ===================== 短弓 =====================

    private static void drawBow(Graphics2D g, Weapon w, int f,
                                int px, int py, boolean facingLeft, long frameIndex) {
        int sign = facingLeft ? -1 : 1;
        int bx = px + (facingLeft ? 8 : 24);
        int by = py + 24;
        int startup = w.startup();
        // 弓弦拉回量（前摇逐渐拉满 0→10px，其余阶段 0）
        double pull = 0;
        boolean nocked = false;
        if (f >= 0 && f < startup) {
            double t = (f + 1) / (double) startup;
            pull = 10 * t;
            nocked = true;
        } else if (f == startup) {
            // 出箭帧：弦向前回弹 2px
            pull = -2;
            nocked = false;
        }
        // 弓身：竖向弧，握把在前 (+8)，上下弓梢收回 (0)
        for (int dy = -16; dy <= 16; dy += 2) {
            double bend = (dy * dy) / 32.0;
            int x = bx + sign * (int) Math.round(8 - bend);
            g.setColor(WOOD_DARK);
            g.fillRect(even(x - sign), even(by + dy), 2, 2);
            g.setColor(Math.abs(dy) <= 4 ? WOOD_HI : WOOD);
            int x2 = x + (sign > 0 ? 1 : -1);
            g.fillRect(even(x2), even(by + dy), 2, 2);
        }
        // 弓弦：两段从弓梢连到弦点（弦点被拉回时在 -pull 处）
        int nockX = bx - sign * (int) Math.round(pull);
        int tipX = bx;
        line2(g, tipX, by - 16, nockX, by, 2, f >= 0 && f <= startup ? STRING : STRING_DIM);
        line2(g, tipX, by + 16, nockX, by, 2, f >= 0 && f <= startup ? STRING : STRING_DIM);
        // 前摇搭箭：从弦点向前画一支搭好的箭
        if (nocked) {
            Color body = WOOD_HI;
            int arrowBackX = nockX - sign * 2;
            int arrowTipX = nockX + sign * 22;
            int lx = Math.min(arrowBackX, arrowTipX);
            int wlen = Math.abs(arrowTipX - arrowBackX);
            g.setColor(body);
            g.fillRect(even(lx), even(by - 1), even(wlen), 2);
            // 箭头
            int headX = sign > 0 ? arrowTipX - 2 : arrowTipX;
            g.setColor(STEEL_HI);
            g.fillRect(even(headX), even(by - 2), 4, 4);
            // 箭羽
            int fX = sign > 0 ? arrowBackX : arrowBackX - 2;
            g.setColor(FEATHER);
            g.fillRect(even(fX), even(by - 3), 2, 2);
            g.fillRect(even(fX), even(by + 1), 2, 2);
        }
        // 待机 / 收招时弓弦不闪；出箭后 3 帧加一点回弹星点
        if (f >= startup && f <= startup + 2) {
            boolean bright = ((frameIndex / 2) % 2) == 0;
            g.setColor(bright ? SPARK_WHITE : SPARK_GOLD);
            g.fillRect(even(bx + sign * 10), even(by - 1), 2, 2);
        }
    }

    // ===================== 箭矢 =====================

    /** 画一支飞行中的箭：{@code x,y} 为 16×6 命中盒左上角；含 6px 身后拖尾。 */
    public static void drawArrow(Graphics2D g, int x, int y, boolean facingLeft) {
        AffineTransform saved = g.getTransform();
        if (facingLeft) {
            // 以命中盒垂直中线镜像（右向画法复用）
            g.translate(2 * x + Weapon.ARROW_WIDTH, 0);
            g.scale(-1, 1);
        }
        // 拖尾：箭尾向左 6px 的淡白残影
        g.setColor(new Color(255, 255, 255, 70));
        g.fillRect(x - 6, y + 2, 6, 2);
        g.setColor(new Color(255, 255, 255, 45));
        g.fillRect(x - 10, y + 2, 4, 2);
        // 箭杆（2px 木色 + 顶边高光）
        g.setColor(WOOD);
        g.fillRect(x + 3, y + 2, 9, 2);
        g.setColor(WOOD_HI);
        g.fillRect(x + 3, y + 2, 9, 1);
        // 箭羽（红白两片）
        g.setColor(FEATHER);
        g.fillRect(x, y + 1, 4, 2);
        g.fillRect(x, y + 4, 4, 2);
        g.setColor(FEATHER_HI);
        g.fillRect(x, y + 1, 4, 1);
        // 金属箭头（4px 尖头）
        g.setColor(STEEL);
        g.fillRect(x + 11, y + 1, 3, 4);
        g.fillRect(x + 14, y + 2, 2, 2);
        g.setColor(STEEL_HI);
        g.fillRect(x + 13, y + 2, 1, 2);
        g.fillRect(x + 15, y + 2, 1, 2);
        g.setTransform(saved);
    }

    // ===================== 命中星爆 =====================

    /**
     * 画武器命中特效：白闪 + 八向像素星点外扩（无血色），12 帧内渐隐。
     *
     * @param g  已平移到世界坐标的画笔
     * @param fx 快照里的命中特效视图
     */
    public static void drawHitFx(Graphics2D g, ExploreSnapshot.HitFxView fx) {
        if (fx == null) {
            return;
        }
        int cx = fx.x() + fx.width() / 2;
        int cy = fx.y() + fx.height() / 2;
        double maxAge = Math.max(1, fx.maxAgeFrames());
        double p = Math.max(0.0, Math.min(1.0, fx.ageFrames() / maxAge));
        int fade = (int) Math.round(255 * (1 - p));
        // A 阶段：整体随进度 0.8 → 1.35 倍扩散（命中瞬间更聚拢，中段更舒展）
        double grow = 0.8 + 0.55 * p;
        // 1) 白闪：最前 3 帧在敌人盒外扩一圈白，逐帧变淡并随扩散张开
        if (fx.ageFrames() <= 2) {
            int alpha = Math.max(0, 190 - fx.ageFrames() * 70);
            int pad = 2 + (int) Math.round(6 * p) + fx.ageFrames() * 2;
            g.setColor(new Color(255, 255, 255, alpha));
            g.fillRect(fx.x() - pad, fx.y() - pad, fx.width() + pad * 2, fx.height() + pad * 2);
        }
        // 2) 八向星点：随进度向外扩张（再乘 grow 扩散系数）并缩小，颜色由白转暖黄再淡出
        double dist = (5 + 22 * p) * grow;
        int block = p < 0.45 ? 4 : 2;
        for (int k = 0; k < 8; k++) {
            double a = k * Math.PI / 4.0;
            // 朝武器来向略微拉长（朝左命中时整体向左偏）
            double stretch = (fx.facingLeft() && Math.cos(a) < 0) ? 1.25 : 1.0;
            int sx = cx + (int) Math.round(Math.cos(a) * dist * stretch);
            int sy = cy + (int) Math.round(Math.sin(a) * dist);
            Color c = (k % 2 == 0 ? SPARK_WHITE : SPARK_GOLD);
            g.setColor(new Color(c.getRed(), c.getGreen(), c.getBlue(), Math.max(0, fade)));
            if (block == 4) {
                g.fillRect(even(sx - 2), even(sy - 2), 4, 4);
                g.fillRect(even(sx - 4), even(sy - 1), 8, 2);
            } else {
                g.fillRect(even(sx - 1), even(sy - 1), 2, 2);
            }
        }
        // 3) 碎屑：6 粒 2~4px 小方块，主要沿武器朝向飞散、略向上抛并受重力下落
        double dirSign = fx.facingLeft() ? -1.0 : 1.0;
        for (int k = 0; k < 6; k++) {
            int seed = (fx.x() * 31 + fx.y() * 17 + k * 97) & 0xFFFF;
            double spread = ((seed % 100) / 100.0 - 0.5) * 2.2; // 约 ±63°
            double speed = 16 + (seed / 7 % 5) * 4;              // 16..32 px / 全程
            double vx = dirSign * (Math.cos(spread) * speed * 0.9 + 8);
            double vy = Math.sin(spread) * speed * 0.8 - 5;
            int px = cx + (int) Math.round(vx * p);
            int py = cy + (int) Math.round(vy * p + 18 * p * p);
            int alpha = (int) Math.round(255 * (1 - p) * (1 - p));
            if (alpha <= 0) {
                continue;
            }
            Color cc = SPARK_CRUMB;
            g.setColor(new Color(cc.getRed(), cc.getGreen(), cc.getBlue(), alpha));
            int size = p < 0.6 ? 4 : 2;
            g.fillRect(even(px - size / 2), even(py - size / 2), size, size);
        }
        // 4) 中心白核（前 6 帧）
        if (fx.ageFrames() <= 6) {
            g.setColor(new Color(255, 255, 255, Math.max(0, 230 - fx.ageFrames() * 35)));
            g.fillRect(even(cx - 2), even(cy - 2), 4, 4);
            g.setColor(new Color(255, 240, 170, Math.max(0, 200 - fx.ageFrames() * 30)));
            g.fillRect(even(cx - 1), even(cy - 3), 2, 6);
            g.fillRect(even(cx - 3), even(cy - 1), 6, 2);
        }
    }

    // ===================== 绘制工具 =====================

    /** 沿圆弧打点（2px 逻辑像素块）：角度以朝右为 0，向上为负；{@code sign=-1} 时水平镜像。 */
    private static void arcBlocks(Graphics2D g, int cx, int cy, int sign, double radius,
                                  double a0, double a1, int block, Color color) {
        g.setColor(color);
        double span = Math.abs(a1 - a0);
        int steps = Math.max(2, (int) Math.ceil(span * radius / 1.6));
        for (int i = 0; i <= steps; i++) {
            double a = a0 + (a1 - a0) * i / steps;
            int dx = (int) Math.round(Math.cos(a) * radius);
            int dy = (int) Math.round(Math.sin(a) * radius);
            int x = cx + sign * dx;
            int y = cy + dy;
            g.fillRect(even(x - block / 2), even(y - block / 2), block, block);
        }
    }

    /** 2px 网格直线（阶梯状像素线），{@code block} 为线宽（2 或 4）。 */
    private static void line2(Graphics2D g, int x0, int y0, int x1, int y1, int block, Color color) {
        g.setColor(color);
        int dx = x1 - x0;
        int dy = y1 - y0;
        int steps = Math.max(1, (int) Math.ceil(Math.max(Math.abs(dx), Math.abs(dy)) / 2.0));
        int half = block / 2;
        for (int i = 0; i <= steps; i++) {
            int x = x0 + (int) Math.round(dx * i / (double) steps);
            int y = y0 + (int) Math.round(dy * i / (double) steps);
            g.fillRect(even(x - half), even(y - half), block, block);
        }
    }

    /** 向下取偶：2px 逻辑像素对齐。 */
    private static int even(int v) {
        return v & ~1;
    }
}
