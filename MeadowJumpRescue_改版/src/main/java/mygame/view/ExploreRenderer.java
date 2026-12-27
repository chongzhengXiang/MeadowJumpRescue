package mygame.view;

import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.Font;
import java.awt.FontMetrics;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.Shape;
import java.awt.geom.AffineTransform;
import mygame.controller.ExploreSnapshot;
import mygame.controller.FrameSnapshot;
import mygame.model.Coin;
import mygame.model.ExploreCatalog;
import mygame.model.ExploreFog;
import mygame.model.ExploreLevel;
import mygame.model.GameConfig;
import mygame.model.Player;
import mygame.view.scene.SceneArt;
import mygame.view.scene.SceneTheme;
import mygame.view.scene.Scenes;

/**
 * 探索闯关画面绘制（视图层）：带相机水平偏移的宽世界场景 + HUD + 右上角小地图（含迷雾）。
 *
 * <p>与单人模式的 {@code GameRenderer}、双人模式的 {@code CoopRenderer} 并列独立。场景按
 * {@code x - camX} 平移绘制（整张宽地形图由 {@link Scenes#paintWideBase} 缓存贴图），
 * 视口外的金币 / 敌人 / 检查点直接跳过；HUD 与右上角小地图在屏幕坐标系绘制，不随相机与震屏移动。</p>
 *
 * <p>B 阶段小地图：右上角 160×110 半透明面板，内嵌 152×85 地图区 + 底部“探索 xx%”。
 * 已探索格网由 {@code ExploreSnapshot.FogView} 提供：已探索格画深蓝底 + 平台顶线 + 地面线，
 * 未探索格纯黑；已激活检查点、终点旗只在被探索后显示；当前视野框与闪烁的玩家点始终显示。</p>
 */
public final class ExploreRenderer {

    private static final Font FONT_HUD = new Font("Microsoft YaHei", Font.BOLD, 15);
    private static final Font FONT_SMALL = new Font("Microsoft YaHei", Font.PLAIN, 12);

    /** 检查点旗子配色。 */
    private static final int CP_POLE = 0xE6EDF5;
    private static final int CP_POLE_DARK = 0x31506E;
    private static final int CP_CLOTH_OFF = 0x566475;
    private static final int CP_CLOTH_OFF_HI = 0x7C8CA0;
    private static final int CP_CLOTH_ON = 0xFFE066;
    private static final int CP_CLOTH_ON_HI = 0xFFF6C2;
    private static final int CP_CLOTH_ON_DARK = 0xC69228;
    private static final int CP_BASE_OFF = 0x31506E;
    private static final int CP_BASE_ON = 0x8A6A2A;

    /** 终点旗配色。 */
    private static final int GOAL_POLE = 0xD1D5DB;
    private static final int GOAL_POLE_DARK = 0x4B5563;
    private static final int GOAL_CLOTH = 0xFF6B7D;
    private static final int GOAL_CLOTH_HI = 0xFFB3BD;
    private static final int GOAL_CLOTH_DARK = 0xB8304A;
    private static final int GOAL_BASE = 0x31506E;
    private static final int GOAL_BASE_TOP = 0x9FB3C8;
    private static final int GOAL_GLINT = 0xFFF3B0;

    /** 小地图面板（右上角）与内部地图区（包可见供视图测试定位像素）。 */
    static final int MAP_PANEL_X = 628;
    static final int MAP_PANEL_Y = 10;
    static final int MAP_PANEL_W = 160;
    static final int MAP_PANEL_H = 110;
    static final int MAP_X = 632;
    static final int MAP_Y = 14;
    static final int MAP_W = 152;
    static final int MAP_H = 85;

    /** 小地图配色：未探索纯黑；已探索深蓝底；平台 / 地面 / 标记线。 */
    private static final Color MAP_BG = new Color(0x14283A);
    private static final Color MAP_PLATFORM = new Color(0x7FB2D9);
    private static final Color MAP_GROUND = new Color(0x5C86A8);
    private static final Color MAP_CHECKPOINT = new Color(0x8FD05F);
    private static final Color MAP_GOAL = new Color(0xFFE066);
    private static final Color MAP_VIEWPORT = new Color(255, 255, 255, 70);
    private static final Color MAP_PLAYER_DIM = new Color(0xFFE066);
    private static final Color MAP_PLAYER_BG = new Color(0x081018);

    private ExploreRenderer() {
        throw new AssertionError("ExploreRenderer is a utility class");
    }

    // ===================== 对外入口 =====================

    /** 画场景 + HUD。 */
    public static void draw(Graphics2D g, ExploreSnapshot snap) {
        if (snap == null) {
            return;
        }
        drawScene(g, snap);
        drawHud(g, snap);
    }

    /** 只画场景（供过关 / 失败浮层把宽世界画面垫在底下）。 */
    public static void drawScene(Graphics2D g, ExploreSnapshot snap) {
        if (snap == null) {
            return;
        }
        ExploreLevel level = ExploreCatalog.level(snap.levelNumber());
        SceneTheme scene = sceneOf(level);
        long frame = snap.frameIndex();
        g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_OFF);
        // 震屏：整幅场景偏移若干像素；HUD 在 draw() 里另画，不跟着抖
        AffineTransform shakeSaved = ScreenShake.push(g, frame, snap.shakeFrames());
        AffineTransform worldSaved = g.getTransform();
        g.translate(-snap.camX(), 0);

        // 静态底图：背景平铺 + 全程地面 + 全图平台（离屏缓存）
        Scenes.paintWideBase(g, scene, level.id(), level.platforms(), level.worldWidth());

        int viewLeft = snap.camX() - 80;
        int viewRight = snap.camX() + GameConfig.WORLD_WIDTH + 80;

        // 金币：先托一层金色柔光，再画像素金币（视口外跳过）
        int coinIndex = 0;
        for (FrameSnapshot.CoinView c : snap.coins()) {
            if (c.x() + Coin.SIZE < viewLeft || c.x() > viewRight) {
                coinIndex++;
                continue;
            }
            SceneArt.coinGlow(g, c.x(), c.y(), frame, coinIndex * 1.7);
            GameRenderer.drawCoin(g, c.x(), c.y());
            coinIndex++;
        }
        // 检查点旗子
        for (ExploreSnapshot.CheckpointView cp : snap.checkpoints()) {
            if (cp.x() + 48 < viewLeft || cp.x() > viewRight) {
                continue;
            }
            drawCheckpoint(g, cp, frame);
        }
        // 终点旗
        if (snap.goalX() + 72 >= viewLeft && snap.goalX() <= viewRight) {
            drawGoalFlag(g, snap.goalX(), snap.goalY(), frame);
        }
        // 障碍：预警中的画落点闪烁标记
        for (FrameSnapshot.EnemyView e : snap.enemies()) {
            if (e.x() + e.width() < viewLeft || e.x() > viewRight) {
                continue;
            }
            if (!e.spawned()) {
                GameRenderer.drawWarningMarker(g, e, frame);
            } else {
                GameRenderer.drawEnemy(g, e);
            }
        }
        // 玩家：皮肤只改外观（与单人模式同一套绘制）
        FrameSnapshot.PlayerView pv = snap.player();
        float alpha = (pv.invincible() && !pv.flashOn()) ? 0.3f : 1.0f;
        PlayerArt.draw(g, pv.x(), pv.y(), Player.Pose.values()[pv.pose()],
                pv.facingLeft(), alpha, Skins.current(), frame);

        // 回到屏幕坐标系：环境动效与暗角不随相机滚动
        g.setTransform(worldSaved);
        Scenes.paintAir(g, scene, frame);
        Scenes.paintForeground(g, scene, frame);
        Scenes.paintVignette(g);
        g.setTransform(shakeSaved);
    }

    /** 关卡主题：下标越界时回落到首个主题。 */
    private static SceneTheme sceneOf(ExploreLevel level) {
        int idx = Math.floorMod(level.themeIndex(), Scenes.all().size());
        return Scenes.all().get(idx);
    }

    // ===================== 检查点 / 终点旗 =====================

    private static void drawCheckpoint(Graphics2D g, ExploreSnapshot.CheckpointView cp, long frame) {
        int x = cp.x();
        int y = cp.y();
        int w = cp.width();
        int h = cp.height();
        boolean on = cp.active();
        // 底座
        g.setColor(new Color(on ? CP_BASE_ON : CP_BASE_OFF));
        g.fillRect(x, y + h - 6, w, 6);
        g.setColor(new Color(on ? CP_CLOTH_ON : CP_CLOTH_OFF));
        g.fillRect(x + 2, y + h - 8, w - 4, 2);
        // 旗杆
        int poleX = x + w / 2 - 2;
        g.setColor(new Color(on ? CP_POLE : CP_CLOTH_OFF_HI));
        g.fillRect(poleX, y, 4, h - 8);
        g.setColor(new Color(CP_POLE_DARK));
        g.fillRect(poleX, y, 1, h - 8);
        // 旗面（向右飘，按帧号做小波浪）
        int wave = ((int) Math.round(Math.sin(frame * 0.14 + x * 0.05) * (on ? 2 : 1))) / 2 * 2;
        int fx = poleX + 4;
        int fy = y + 4 + wave;
        int fw = 20;
        int fh = 14;
        g.setColor(new Color(on ? CP_CLOTH_ON_DARK : CP_BASE_OFF));
        g.fillRect(fx, fy, fw, fh);
        g.setColor(new Color(on ? CP_CLOTH_ON : CP_CLOTH_OFF));
        g.fillRect(fx, fy + 2, fw, fh - 4);
        g.setColor(new Color(on ? CP_CLOTH_ON_HI : CP_CLOTH_OFF_HI));
        g.fillRect(fx, fy + 2, fw - 6, 2);
        if (on) {
            // 激活后旗尾闪一颗小星
            boolean bright = ((frame / 8) % 2) == 0;
            g.setColor(new Color(bright ? CP_CLOTH_ON_HI : CP_CLOTH_ON));
            g.fillRect(fx + fw, fy + 4, 4, 2);
            g.fillRect(fx + fw + 2, fy + 1, 2, 8);
        }
    }

    private static void drawGoalFlag(Graphics2D g, int x, int y, long frame) {
        // 底座
        g.setColor(new Color(GOAL_BASE));
        g.fillRect(x + 2, y + 56, 30, 8);
        g.setColor(new Color(GOAL_BASE_TOP));
        g.fillRect(x + 4, y + 54, 26, 4);
        // 旗杆与杆顶球
        g.setColor(new Color(GOAL_POLE_DARK));
        g.fillRect(x + 17, y + 6, 6, 50);
        g.setColor(new Color(GOAL_POLE));
        g.fillRect(x + 18, y + 6, 3, 48);
        g.fillRect(x + 15, y + 2, 10, 6);
        g.setColor(new Color(GOAL_CLOTH_HI));
        g.fillRect(x + 17, y + 3, 4, 2);
        // 旗面（向右飘，波浪）
        int wave = ((int) Math.round(Math.sin(frame * 0.12) * 2)) / 2 * 2;
        int fx = x + 23;
        int fy = y + 10 + wave;
        int fw = 34;
        int fh = 22;
        g.setColor(new Color(GOAL_CLOTH_DARK));
        g.fillRect(fx, fy, fw, fh);
        g.setColor(new Color(GOAL_CLOTH));
        g.fillRect(fx + 2, fy + 2, fw - 4, fh - 4);
        g.setColor(new Color(GOAL_CLOTH_HI));
        g.fillRect(fx + 4, fy + 4, fw - 12, 3);
        // 旗面中央的四角星标记
        g.setColor(new Color(GOAL_GLINT));
        g.fillRect(fx + 13, fy + 9, 10, 4);
        g.fillRect(fx + 15, fy + 6, 6, 10);
        // 旗顶闪点
        if (((frame / 10) % 2) == 0) {
            g.setColor(new Color(CP_CLOTH_ON));
            g.fillRect(x + 8, y - 6, 4, 4);
            g.fillRect(x + 28, y - 10, 4, 4);
        }
    }

    // ===================== HUD =====================

    private static void drawHud(Graphics2D g, ExploreSnapshot snap) {
        g.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);

        // 左上：模式 + 关卡名
        g.setFont(FONT_HUD);
        g.setColor(Color.WHITE);
        g.drawString("探索闯关 · 第 " + snap.levelNumber() + " 关 · " + snap.levelName(), 14, 24);

        // 左上第二行：金币进度 + 用时（右上角整块留给 B 阶段小地图）
        g.setFont(FONT_SMALL);
        g.setColor(new Color(0xFFE066));
        String coinText = "金币 " + snap.coinsCollected() + "/" + snap.coinsTotal();
        g.drawString(coinText, 14, 44);
        FontMetrics fm = g.getFontMetrics();
        g.setColor(new Color(0xBFD3E6));
        g.drawString("用时 " + GameRenderer.oneDecimal(snap.elapsedMs() / 1000.0) + " 秒",
                14 + fm.stringWidth(coinText) + 14, 44);

        // 生命爱心：第二行中部（不占右上角）
        GameRenderer.drawHearts(g, 430, 32, snap.lives(), snap.initialLives());

        // 检查点激活提示（2 秒内）
        if (snap.checkpointActivatedAtMs() >= 0
                && snap.elapsedMs() - snap.checkpointActivatedAtMs() <= 2000.0) {
            g.setFont(FONT_SMALL);
            g.setColor(new Color(0x8FD05F));
            drawCentered(g, "检查点已激活", 400, 84);
        }

        // 开局 10 秒内的操作提示
        if (snap.elapsedMs() <= 10_000.0) {
            g.setFont(FONT_SMALL);
            g.setColor(new Color(0xBFD3E6));
            drawCentered(g, "←/→ 或 A/D 移动 · 空格/W/↑ 跳跃 · S/↓ 下穿 · Esc 返回", 400, 590);
        }

        // 右上角小地图 + 迷雾（B 阶段）
        drawMinimap(g, snap);
        g.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_OFF);
    }

    // ===================== 小地图 + 迷雾 =====================

    /**
     * 右上角小地图：整张世界缩略图（不随相机滚动），未探索格纯黑，已探索格画平台顶线与地面线；
     * 已激活检查点 / 终点旗只在被探索后显示；当前视野框与闪烁玩家点始终显示；底部显示探索百分比。
     */
    private static void drawMinimap(Graphics2D g, ExploreSnapshot snap) {
        ExploreLevel level = ExploreCatalog.level(snap.levelNumber());
        ExploreSnapshot.FogView fog = snap.fog();
        int worldW = level.worldWidth();
        int worldH = GameConfig.WORLD_HEIGHT;

        // 面板底与描边（圆角用抗锯齿，地图内容仍走像素硬边）
        g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
        g.setColor(new Color(8, 14, 24, 205));
        g.fillRoundRect(MAP_PANEL_X, MAP_PANEL_Y, MAP_PANEL_W, MAP_PANEL_H, 10, 10);
        g.setColor(new Color(0x4E7396));
        g.setStroke(new BasicStroke(1f));
        g.drawRoundRect(MAP_PANEL_X, MAP_PANEL_Y, MAP_PANEL_W, MAP_PANEL_H, 10, 10);
        g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_OFF);

        double sx = MAP_W / (double) worldW;
        double sy = MAP_H / (double) worldH;
        Shape oldClip = g.getClip();
        g.clipRect(MAP_X, MAP_Y, MAP_W, MAP_H);

        // 1) 未探索：纯黑底
        g.setColor(Color.BLACK);
        g.fillRect(MAP_X, MAP_Y, MAP_W, MAP_H);

        // 2) 已探索格：深蓝底 + 平台顶线 + 地面线（逐格裁剪，只画已探索范围）
        int cols = fog.cols();
        int rows = fog.rows();
        for (int r = 0; r < rows; r++) {
            for (int c = 0; c < cols; c++) {
                if (!fog.isExplored(c, r)) {
                    continue;
                }
                int x0 = mapCellLeft(c, worldW);
                int x1 = mapCellLeft(c + 1, worldW);
                int y0 = mapCellTop(r, worldH);
                int y1 = mapCellTop(r + 1, worldH);
                g.setClip(Math.max(MAP_X, x0), Math.max(MAP_Y, y0),
                        Math.max(1, x1 - x0), Math.max(1, y1 - y0));
                g.setColor(MAP_BG);
                g.fillRect(x0, y0, Math.max(1, x1 - x0), Math.max(1, y1 - y0));
                g.setColor(MAP_PLATFORM);
                for (GameConfig.Platform p : level.platforms()) {
                    int py = MAP_Y + (int) Math.round(p.y() * sy);
                    int px0 = MAP_X + (int) Math.round(p.x() * sx);
                    int px1 = MAP_X + (int) Math.round((p.x() + p.width()) * sx);
                    g.fillRect(px0, py, Math.max(1, px1 - px0), 2);
                }
                int gy = MAP_Y + (int) Math.round(GameConfig.GROUND_TOP * sy);
                g.setColor(MAP_GROUND);
                g.fillRect(MAP_X, gy, MAP_W, 2);
            }
        }
        g.setClip(MAP_X, MAP_Y, MAP_W, MAP_H);

        // 3) 已激活检查点（绿点）
        for (ExploreSnapshot.CheckpointView cp : snap.checkpoints()) {
            if (!cp.active()) {
                continue;
            }
            int cxw = cp.x() + cp.width() / 2;
            int cyw = cp.y() + cp.height() / 2;
            if (!fog.isExplored(ExploreFog.colOf(cxw, worldW), ExploreFog.rowOf(cyw))) {
                continue;
            }
            int cx = MAP_X + (int) Math.round(cxw * sx);
            int cy = MAP_Y + (int) Math.round(cyw * sy);
            g.setColor(MAP_CHECKPOINT);
            g.fillRect(cx - 1, cy - 2, 3, 5);
        }

        // 4) 终点旗（金色小旗，所在格已探索才显示）
        int goalCx = level.goalX() + ExploreLevel.GOAL_WIDTH / 2;
        int goalCy = level.goalY() + ExploreLevel.GOAL_HEIGHT / 2;
        if (fog.isExplored(ExploreFog.colOf(goalCx, worldW), ExploreFog.rowOf(goalCy))) {
            int gx = MAP_X + (int) Math.round(goalCx * sx);
            int gy = MAP_Y + (int) Math.round(level.goalY() * sy);
            int poleH = Math.max(4, (int) Math.round(ExploreLevel.GOAL_HEIGHT * sy));
            g.setColor(MAP_GOAL);
            g.fillRect(gx, gy, 2, poleH);
            g.fillRect(gx + 2, gy, 5, 4);
        }

        // 5) 当前视野框（细白框，标示相机正看向哪一段）
        int vx = MAP_X + (int) Math.round(snap.camX() * sx);
        int vw = Math.max(4, (int) Math.round(GameConfig.WORLD_WIDTH * sx));
        g.setColor(MAP_VIEWPORT);
        g.drawRect(vx, MAP_Y, vw, MAP_H - 1);

        // 6) 玩家位置点（闪烁）
        FrameSnapshot.PlayerView pv = snap.player();
        int pcx = Math.max(0, Math.min(worldW - 1, pv.x() + pv.width() / 2));
        int pcy = Math.max(0, Math.min(worldH - 1, pv.y() + pv.height() / 2));
        int px = MAP_X + (int) Math.round(pcx * sx);
        int py = MAP_Y + (int) Math.round(pcy * sy);
        boolean bright = ((snap.frameIndex() / 10) % 2) == 0;
        g.setColor(MAP_PLAYER_BG);
        g.fillRect(px - 2, py - 2, 5, 5);
        g.setColor(bright ? Color.WHITE : MAP_PLAYER_DIM);
        g.fillRect(px - 1, py - 1, 3, 3);

        g.setClip(oldClip);

        // 地图边框
        g.setColor(new Color(0x3D6284));
        g.drawRect(MAP_X - 1, MAP_Y - 1, MAP_W + 2, MAP_H + 2);

        // 底部探索百分比
        g.setFont(FONT_SMALL);
        g.setColor(fog.percent() >= 100 ? new Color(0x8FD05F) : new Color(0xFFE066));
        drawCentered(g, "探索 " + fog.percent() + "%",
                MAP_PANEL_X + MAP_PANEL_W / 2, MAP_PANEL_Y + MAP_PANEL_H - 5);
    }

    /** 第 {@code col} 列左边界在小地图上的 x（世界宽度按比例映射到 MAP_W）。 */
    private static int mapCellLeft(int col, int worldW) {
        int wx = Math.min(worldW, col * ExploreFog.CELL);
        return MAP_X + (int) Math.round(wx * MAP_W / (double) worldW);
    }

    /** 第 {@code row} 行上边界在小地图上的 y（世界高度 600 映射到 MAP_H）。 */
    private static int mapCellTop(int row, int worldH) {
        int wy = Math.min(worldH, row * ExploreFog.CELL);
        return MAP_Y + (int) Math.round(wy * MAP_H / (double) worldH);
    }

    private static void drawCentered(Graphics2D g, String text, int cx, int baseline) {
        FontMetrics fm = g.getFontMetrics();
        g.drawString(text, cx - fm.stringWidth(text) / 2, baseline);
    }
}
