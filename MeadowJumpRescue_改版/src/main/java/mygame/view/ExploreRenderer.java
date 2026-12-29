package mygame.view;

import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.Font;
import java.awt.FontMetrics;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.Shape;
import java.awt.geom.AffineTransform;
import java.util.List;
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
 * <p>B 阶段小地图（路线 1 房间块式迷雾）：右上角 160×110 半透明面板，内嵌 152×85 地图区 +
 * 底部“探索 xx%”。探索以房间块（{@code ExploreLevel.Room}）为单位：未探索区是空白深底
 * {@link #MAP_UNKNOWN}（不画格线）；已点亮房间整块画成 {@link #MAP_BG} 填充 + 1px
 * {@link #MAP_ROOM_EDGE} 描边 + 低对比地面基线，块间留暗缝；新点亮房间描边闪 0.8s
 * （{@link #MAP_ROOM_FLASH} 渐回）；检查点 / 终点 / 晶石 / 钥匙 / 闸门图标只在所在房间已亮时显示。</p>
 *
 * <p>A 阶段（轻量探索感）：世界里画支线晶石、钥匙与藤蔓闸门；小地图额外标出已亮房间里的
 * 晶石 / 钥匙 / 闸门；{@link #drawFullMap} 画 Tab 全屏地图（叠在暂停的画面上），已亮块顶部
 * 显示房间名与放大版图标，下方图例、统计（已发现 n/3 个区域）与“空白 = 尚未发现的区域”说明。</p>
 */
public final class ExploreRenderer {

    private static final Font FONT_HUD = new Font("Microsoft YaHei", Font.BOLD, 15);
    private static final Font FONT_SMALL = new Font("Microsoft YaHei", Font.PLAIN, 12);
    private static final Font FONT_BIG = new Font("Microsoft YaHei", Font.BOLD, 22);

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

    /** 小地图房间块配色（路线 1）：未探索空白深底；已亮房间深蓝底 + 浅蓝描边 + 低对比地面基线。 */
    private static final Color MAP_UNKNOWN = new Color(0x0A121E);
    private static final Color MAP_BG = new Color(0x14283A);
    private static final Color MAP_ROOM_EDGE = new Color(0x6FA3CC);
    private static final Color MAP_ROOM_FLASH = new Color(0xBFE6FF);
    private static final Color MAP_GROUND = new Color(0x3C5F7E);
    private static final Color MAP_ROOM_NAME = new Color(0xBFD3E6);
    /** 新点亮房间描边闪边时长（毫秒）。 */
    private static final double ROOM_FLASH_MS = 800.0;
    private static final Color MAP_CHECKPOINT = new Color(0x8FD05F);
    private static final Color MAP_GOAL = new Color(0xFFE066);
    private static final Color MAP_VIEWPORT = new Color(255, 255, 255, 70);
    private static final Color MAP_PLAYER_DIM = new Color(0xFFE066);
    private static final Color MAP_PLAYER_BG = new Color(0x081018);
    private static final Color MAP_PEARL = new Color(0x5BE7FF);
    private static final Color MAP_KEY = new Color(0xFFD24A);
    private static final Color MAP_GATE = new Color(0xFF8A5C);
    /** C2：可破坏藤蔓墙的小地图标记色（与闸门橙、检查点亮绿都区分开的黄绿）。 */
    private static final Color MAP_WALL = new Color(0x9ACB55);
    /** C3：压力板 / 限时藤门（关 / 开）的小地图标记色。 */
    private static final Color MAP_PLATE = new Color(0xFFB347);
    private static final Color MAP_TIMED_GATE = new Color(0xFF5C7A);
    private static final Color MAP_TIMED_GATE_OPEN = new Color(0xFFD24A);

    /** Tab 全屏地图：面板与内部地图区的位置尺寸（包可见，供视图测试定位像素）。 */
    static final int FULL_PANEL_X = 56;
    static final int FULL_PANEL_Y = 48;
    static final int FULL_PANEL_W = 688;
    static final int FULL_PANEL_H = 504;
    static final int FULL_MAP_X = 80;
    static final int FULL_MAP_Y = 104;
    static final int FULL_MAP_W = 640;
    static final int FULL_MAP_H = 240;

    /** 晶石 / 钥匙 / 藤蔓闸门的点阵配色（2px 逻辑像素）。 */
    private static final int PEARL_DARK = 0x1B6F8C;
    private static final int PEARL_HI = 0xE8FFFF;
    private static final int PEARL_BODY = 0x4FD8F5;
    private static final int PEARL_SHADE = 0x2AA3C4;
    private static final int PEARL_CORE = 0xFFE98A;
    private static final int KEY_DARK = 0x8A5A12;
    private static final int KEY_BODY = 0xFFD24A;
    private static final int KEY_HI = 0xFFF7CE;
    private static final int KEY_SHADE = 0xC98A22;

    private static final String[] PEARL_ART = {
            "....oo....",
            "...oHco...",
            "..oHHcco..",
            ".oHHcccco.",
            "oHccggccdo",
            "occcggccdo",
            ".occcccdo.",
            "..occcdo..",
            "...ocdo...",
            "....oo...."};
    private static final String[] KEY_ART = {
            "...oooo...",
            "..oHGGdo..",
            ".oHoooodo.",
            ".oHoooodo.",
            ".oGoooGdo.",
            "..oGGGdo..",
            "...oGdo...",
            "...oGdo...",
            "...oGdo...",
            "...oGdo...",
            "...oGGGGdo",
            "...oGdodo.",
            "...oGdo...",
            "...oooo..."};

    private static final Color GATE_DARK = new Color(0x163323);
    private static final Color GATE_VINE = new Color(0x2E6B3F);
    private static final Color GATE_VINE_DARK = new Color(0x214E31);
    private static final Color GATE_VINE_HI = new Color(0x4E9E58);
    private static final Color GATE_THORN = new Color(0xE06A6A);
    private static final Color GATE_LOCK = new Color(0xFFD24A);
    private static final Color GATE_LOCK_HI = new Color(0xFFF3B0);

    /** C2 可破坏藤蔓墙配色：比钥匙闸门更亮更偏黄绿的厚藤墙；裂纹与缺口用来表达受损程度。 */
    private static final Color WALL_DARK = new Color(0x1A2A12);
    private static final Color WALL_VINE = new Color(0x5E9A3E);
    private static final Color WALL_VINE_DARK = new Color(0x467A2E);
    private static final Color WALL_VINE_HI = new Color(0x9ACB55);
    private static final Color WALL_LEAF = new Color(0xD2E96B);
    private static final Color WALL_CRACK = new Color(0x0C1408);
    private static final Color WALL_HOLE = new Color(0x0A121E);

    /** C3 踩板限时藤门配色：赤暮荆棘主题的锈红棘藤 + 琥珀提示；压力板为石座 + 琥珀符文。 */
    private static final Color THORN_GATE_DARK = new Color(0x2A1510);
    private static final Color THORN_GATE_VINE = new Color(0x7A3B24);
    private static final Color THORN_GATE_VINE_DARK = new Color(0x5E2C1C);
    private static final Color THORN_GATE_HI = new Color(0xC96A3A);
    private static final Color THORN_GATE_THORN = new Color(0xE8A45C);
    private static final Color THORN_EMBER_OFF = new Color(0x4E2A1E);
    private static final Color THORN_GLOW = new Color(0xFFB347);
    private static final Color THORN_WARN = new Color(0xFF6B4A);
    private static final Color PLATE_BASE = new Color(0x3A2B2A);
    private static final Color PLATE_TOP = new Color(0x6E4A3A);
    private static final Color PLATE_HI = new Color(0xA06A48);
    private static final Color PLATE_IDLE_RUNE = new Color(0xC98A4A);
    private static final Color PLATE_ACTIVE = new Color(0xFFB347);
    private static final Color PLATE_ACTIVE_HI = new Color(0xFFE066);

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
        // 支线晶石（只画未拾取的）
        for (ExploreSnapshot.PearlView pv2 : snap.pearls()) {
            if (pv2.collected() || pv2.x() + ExploreLevel.PEARL_SIZE < viewLeft || pv2.x() > viewRight) {
                continue;
            }
            drawPearl(g, pv2.x(), pv2.y(), frame);
        }
        // 钥匙（只画未拾取的）
        for (ExploreSnapshot.KeyView kv : snap.keys()) {
            if (kv.collected() || kv.x() + ExploreLevel.KEY_WIDTH < viewLeft || kv.x() > viewRight) {
                continue;
            }
            drawKey(g, kv.x(), kv.y(), frame);
        }
        // 藤蔓闸门（锁闭时画整座藤墙，开启后只剩底部断桩）
        for (ExploreSnapshot.GateView gv : snap.gates()) {
            if (gv.x() + gv.width() < viewLeft || gv.x() > viewRight) {
                continue;
            }
            drawGate(g, gv, frame);
        }
        // C2：可破坏藤蔓墙（只画未破的；hp 越低裂纹越多）
        for (ExploreSnapshot.WallView wv : snap.walls()) {
            if (wv.x() + wv.width() < viewLeft || wv.x() > viewRight) {
                continue;
            }
            drawBreakWall(g, wv, frame);
        }
        // C3：压力板 + 踩板限时藤门（在藤墙之后绘制，被踩板与倒计时条在最上层）
        for (ExploreSnapshot.PlateView plv : snap.plates()) {
            if (plv.x() + plv.width() < viewLeft || plv.x() > viewRight) {
                continue;
            }
            drawPlate(g, plv, frame);
        }
        for (ExploreSnapshot.TimedGateView tgv : snap.timedGates()) {
            if (tgv.x() + tgv.width() < viewLeft || tgv.x() > viewRight) {
                continue;
            }
            drawTimedGate(g, tgv, frame);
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
        // D 阶段：武器本体（待机持握 / 前摇 / 命中 / 收招）+ 箭矢 + 命中星爆
        if (snap.weapon() != null) {
            WeaponArt.drawWeapon(g, snap.weapon(), pv.x(), pv.y(), pv.facingLeft(), frame);
        }
        for (ExploreSnapshot.ArrowView av : snap.arrows()) {
            if (av.x() + 24 < viewLeft || av.x() - 12 > viewRight) {
                continue;
            }
            WeaponArt.drawArrow(g, av.x(), av.y(), av.facingLeft());
        }
        for (ExploreSnapshot.HitFxView hf : snap.hitFx()) {
            if (hf.x() + hf.width() + 32 < viewLeft || hf.x() - 32 > viewRight) {
                continue;
            }
            WeaponArt.drawHitFx(g, hf);
        }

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

        // 左上第三行：支线晶石 + 钥匙（没有钥匙闸门的关卡只显示晶石）+ 武器
        String pearlText = "晶石 " + snap.pearlsCollected() + "/" + snap.pearlsTotal();
        g.setColor(new Color(0x5BE7FF));
        g.drawString(pearlText, 14, 64);
        int thirdX = 14 + fm.stringWidth(pearlText) + 14;
        int keyCollected = 0;
        for (ExploreSnapshot.KeyView kv : snap.keys()) {
            if (kv.collected()) {
                keyCollected++;
            }
        }
        if (!snap.keys().isEmpty()) {
            String keyText = "钥匙 " + keyCollected + "/" + snap.keys().size();
            g.setColor(keyCollected >= snap.keys().size() ? new Color(0xFFD24A) : new Color(0xBFD3E6));
            g.drawString(keyText, thirdX, 64);
            thirdX += fm.stringWidth(keyText) + 14;
        }
        // C2：可破坏藤蔓墙进度（只有带墙的关卡显示；全破变亮绿）
        if (snap.wallsTotal() > 0) {
            String wallText = wallHudText(snap);
            g.setColor(snap.wallsBroken() >= snap.wallsTotal()
                    ? new Color(0x8FD05F) : new Color(0xBFD3E6));
            g.drawString(wallText, thirdX, 64);
            thirdX += fm.stringWidth(wallText) + 14;
        }
        // D 阶段：武器名（仅短弓显示箭数，用尽变橙）
        ExploreSnapshot.WeaponView wv = snap.weapon();
        if (wv != null && wv.weapon() != null) {
            g.setColor(new Color(0xE8F1FA));
            g.drawString(wv.weapon().label(), thirdX, 64);
            if (wv.quiver() > 0) {
                g.setColor(wv.ammo() <= 0 ? new Color(0xFF9A6C) : new Color(0x8FD05F));
                g.drawString(" · 箭 " + wv.ammo() + "/" + wv.quiver(),
                        thirdX + fm.stringWidth(wv.weapon().label()), 64);
            }
        }

        // 生命爱心：第二行中部（不占右上角）
        GameRenderer.drawHearts(g, 430, 32, snap.lives(), snap.initialLives());

        // 检查点激活提示（2 秒内）
        if (snap.checkpointActivatedAtMs() >= 0
                && snap.elapsedMs() - snap.checkpointActivatedAtMs() <= 2000.0) {
            g.setFont(FONT_SMALL);
            g.setColor(new Color(0x8FD05F));
            drawCentered(g, "检查点已激活", 400, 84);
        }
        // 钥匙 / 闸门 / 藤蔓墙提示（同一位置互斥：钥匙 > 闸门 > 破墙 > 命中墙 > 撞墙）
        String hint = hudHintText(snap);
        if (!hint.isEmpty()) {
            g.setFont(FONT_SMALL);
            // 半透明深色底条：提示位正好压在月亮/云层上时也能看清
            FontMetrics hfm = g.getFontMetrics();
            int hw = hfm.stringWidth(hint);
            int top = 106 - hfm.getAscent() - 4;
            int hh = hfm.getAscent() + hfm.getDescent() + 8;
            g.setColor(new Color(4, 10, 18, 185));
            g.fillRoundRect(400 - hw / 2 - 12, top, hw + 24, hh, 9, 9);
            g.setColor(hudHintColor(snap));
            drawCentered(g, hint, 400, 106);
        }

        // 空箭袋提示（短弓射完 12 支）：常驻在钥匙 / 闸门提示下方
        if (wv != null && wv.quiver() > 0 && wv.ammo() <= 0) {
            g.setFont(FONT_SMALL);
            g.setColor(new Color(0xFF9A6C));
            drawCentered(g, "箭袋空了 —— 碰检查点可反复补满", 400, 128);
        }

        // 开局 10 秒内的操作提示
        if (snap.elapsedMs() <= 10_000.0) {
            g.setFont(FONT_SMALL);
            g.setColor(new Color(0xBFD3E6));
            drawCentered(g, "←/→ 或 A/D 移动 · 空格/W/↑ 跳跃 · S/↓ 下穿 · J 攻击 · Tab 地图 · Esc 放弃本关", 400, 582);
        }

        // 右上角小地图 + 迷雾（B 阶段）
        drawMinimap(g, snap);
        g.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_OFF);
    }

    // ===================== 晶石 / 钥匙 / 藤蔓闸门 =====================

    /** 20×20 像素晶石：脉冲柔光 + 点阵钻石（只画未拾取的）。 */
    private static void drawPearl(Graphics2D g, int x, int y, long frame) {
        boolean pulse = ((frame / 12) % 2) == 0;
        g.setColor(new Color(89, 227, 255, pulse ? 46 : 24));
        g.fillRect(x - 2, y - 2, ExploreLevel.PEARL_SIZE + 4, ExploreLevel.PEARL_SIZE + 4);
        GameRenderer.drawArt(g, PEARL_ART, (ch) -> switch (ch) {
            case 'o' -> PEARL_DARK;
            case 'H' -> PEARL_HI;
            case 'c' -> PEARL_BODY;
            case 'd' -> PEARL_SHADE;
            case 'g' -> PEARL_CORE;
            default -> 0;
        }, x, y, false, 1.0f);
    }

    /** 20×28 像素金钥匙：上下轻晃 + 柔光 + 点阵钥匙（只画未拾取的）。 */
    private static void drawKey(Graphics2D g, int x, int y, long frame) {
        int bob = ((frame / 10) % 2) == 0 ? 0 : -2;
        g.setColor(new Color(255, 210, 74, 40));
        g.fillRect(x - 3, y + bob - 2, ExploreLevel.KEY_WIDTH + 6, ExploreLevel.KEY_HEIGHT + 4);
        GameRenderer.drawArt(g, KEY_ART, (ch) -> switch (ch) {
            case 'o' -> KEY_DARK;
            case 'G' -> KEY_BODY;
            case 'H' -> KEY_HI;
            case 'd' -> KEY_SHADE;
            default -> 0;
        }, x, y + bob, false, 1.0f);
    }

    /** 藤蔓闸门：锁闭时画整面藤墙（格子纹理 + 藤梁 + 棘刺 + 金锁），开启后只剩底部断桩。 */
    private static void drawGate(Graphics2D g, ExploreSnapshot.GateView gv, long frame) {
        int x = gv.x();
        int y = gv.y();
        int w = gv.width();
        int h = gv.height();
        if (!gv.locked()) {
            g.setColor(GATE_DARK);
            g.fillRect(x, y + h - 10, 8, 10);
            g.fillRect(x + w - 8, y + h - 10, 8, 10);
            g.setColor(GATE_VINE);
            g.fillRect(x + 2, y + h - 10, 2, 8);
            g.fillRect(x + w - 6, y + h - 10, 2, 8);
            return;
        }
        g.setColor(GATE_DARK);
        g.fillRect(x, y, w, h);
        for (int yy = 0; yy < h; yy += 8) {
            for (int xx = 0; xx < w; xx += 8) {
                boolean alt = ((xx / 8 + yy / 8) % 2) == 0;
                g.setColor(alt ? GATE_VINE : GATE_VINE_DARK);
                g.fillRect(x + xx, y + yy, Math.min(7, w - xx), Math.min(6, h - yy));
            }
        }
        for (int yy = 24; yy < h - 8; yy += 48) {
            g.setColor(GATE_VINE_HI);
            g.fillRect(x, y + yy, w, 4);
            g.setColor(GATE_DARK);
            g.fillRect(x, y + yy + 4, w, 2);
        }
        for (int xx = 2; xx < w; xx += 8) {
            g.setColor(GATE_THORN);
            g.fillRect(x + xx, y - 4, 4, 6);
        }
        int sway = ((int) (frame / 16)) % 2;
        for (int yy = 20; yy < h - 8; yy += 24) {
            g.setColor(GATE_THORN);
            g.fillRect(x - 4 + sway * 2, y + yy, 4, 4);
            g.fillRect(x + w - sway * 2, y + yy + 10, 4, 4);
        }
        // 金锁牌
        int lx = x + w / 2 - 8;
        int ly = y + h / 2 - 14;
        g.setColor(GATE_LOCK);
        g.fillRect(lx, ly, 16, 18);
        g.setColor(GATE_LOCK_HI);
        g.fillRect(lx + 2, ly + 2, 12, 3);
        g.setColor(GATE_DARK);
        g.fillRect(lx + 6, ly + 6, 4, 6);
        g.fillRect(lx + 7, ly + 8, 2, 6);
    }

    /**
     * C2 可破坏藤蔓墙：亮黄绿厚藤格 + 藤梁 + 叶尖摆动；{@code hp < maxHp} 时每少 1 hp
     * 多画一条主裂纹与一处缺口，{@code hp == 1} 时裂纹延伸到墙顶（一眼看出快破了）。
     */
    private static void drawBreakWall(Graphics2D g, ExploreSnapshot.WallView wv, long frame) {
        int x = wv.x();
        int y = wv.y();
        int w = wv.width();
        int h = wv.height();
        g.setColor(WALL_DARK);
        g.fillRect(x, y, w, h);
        for (int yy = 0; yy < h; yy += 8) {
            for (int xx = 0; xx < w; xx += 8) {
                boolean alt = ((xx / 8 + yy / 8) % 2) == 0;
                g.setColor(alt ? WALL_VINE : WALL_VINE_DARK);
                g.fillRect(x + xx, y + yy, Math.min(7, w - xx), Math.min(6, h - yy));
            }
        }
        // 藤梁
        for (int yy = 20; yy < h - 8; yy += 44) {
            g.setColor(WALL_VINE_HI);
            g.fillRect(x, y + yy, w, 4);
            g.setColor(WALL_DARK);
            g.fillRect(x, y + yy + 4, w, 2);
        }
        // 叶尖：墙顶一排 + 两侧随帧摆动
        int sway = ((int) (frame / 16)) % 2;
        for (int xx = 2; xx < w; xx += 8) {
            g.setColor(WALL_LEAF);
            g.fillRect(x + xx, y - 4, 4, 6);
        }
        for (int yy = 26; yy < h - 8; yy += 36) {
            g.setColor(WALL_LEAF);
            g.fillRect(x - 4 + sway * 2, y + yy, 4, 4);
            g.fillRect(x + w - sway * 2, y + yy + 14, 4, 4);
        }
        // 损伤：按已扣 hp 数画裂纹、缺口与亮切面
        int damage = wv.maxHp() - wv.hp();
        for (int d = 0; d < damage; d++) {
            int cy = y + 30 + d * Math.max(1, (h - 90) / wv.maxHp());
            int cx = x + (d % 2 == 0 ? w / 2 - 2 : w / 2 + 2);
            g.setColor(WALL_CRACK);
            g.fillRect(cx - 2, cy, 4, 18);
            g.fillRect(cx - 6, cy + 12, 4, 12);
            g.fillRect(cx + 2, cy + 20, 4, 14);
            g.fillRect(cx - 8, cy + 34, 4, 8);
            g.setColor(WALL_HOLE);
            g.fillRect(x + (d % 2 == 0 ? 4 : w - 12), cy + 6, 8, 10);
            g.setColor(WALL_LEAF);
            g.fillRect(cx - 4, cy - 2, 2, 6);
        }
        // 只剩 1 hp：裂纹从墙顶裂下来
        if (wv.hp() == 1 && wv.maxHp() > 1) {
            g.setColor(WALL_CRACK);
            g.fillRect(x + w / 2 - 2, y, 4, 22);
            g.fillRect(x + w / 2 - 6, y + 10, 4, 10);
            g.setColor(WALL_LEAF);
            g.fillRect(x + w / 2 + 2, y - 2, 2, 8);
        }
    }

    // ===================== 压力板 / 限时藤门（C3） =====================

    /** 压力板：未踩为贴地石座 + 呼吸符文 + 头顶小箭标；踩住时下沉 2px、亮琥珀 + 柔光 + 3 颗上升火星。 */
    private static void drawPlate(Graphics2D g, ExploreSnapshot.PlateView pv, long frame) {
        int x = pv.x();
        int y = pv.y();
        int w = pv.width();
        int h = pv.height();
        if (pv.pressed()) {
            // 柔光 + 下沉 2px 的亮板
            g.setColor(new Color(255, 179, 71, 70));
            g.fillRect(x + 4, y - 10, w - 8, 10);
            g.setColor(PLATE_BASE);
            g.fillRect(x, y + 4, w, h - 4);
            g.setColor(PLATE_ACTIVE);
            g.fillRect(x + 2, y + 4, w - 4, 3);
            g.setColor(PLATE_ACTIVE_HI);
            g.fillRect(x + 4, y + 4, w - 8, 1);
            g.setColor(PLATE_HI);
            g.fillRect(x + 2, y + 6, 2, 2);
            g.fillRect(x + w - 4, y + 6, 2, 2);
            // 3 颗上升火星（固定公式，不随机）
            for (int k = 0; k < 3; k++) {
                int rise = (int) ((frame + k * 7) % 18);
                int fx = x + 14 + k * 16;
                int fy = y - 2 - rise;
                g.setColor(k == 1 ? PLATE_ACTIVE_HI : PLATE_ACTIVE);
                g.fillRect(fx, fy, 2, 2);
            }
            return;
        }
        // 未踩：石座 + 顶面高光 + 铆钉 + 呼吸符文
        g.setColor(PLATE_BASE);
        g.fillRect(x, y + 2, w, h - 2);
        g.setColor(PLATE_TOP);
        g.fillRect(x + 1, y + 2, w - 2, 3);
        g.setColor(PLATE_HI);
        g.fillRect(x + 1, y + 2, w - 2, 1);
        g.setColor(PLATE_BASE);
        g.fillRect(x + 2, y + 6, 2, 2);
        g.fillRect(x + w - 4, y + 6, 2, 2);
        boolean pulse = ((frame / 12) % 2) == 0;
        g.setColor(pulse ? PLATE_IDLE_RUNE : PLATE_HI);
        g.fillRect(x + w / 2 - 10, y + 4, 20, 2);
        // 待机提示：板正上方的小琥珀下指箭头，上下浮 1px
        int bob = pulse ? 0 : 1;
        g.setColor(PLATE_IDLE_RUNE);
        g.fillRect(x + w / 2 - 2, y - 10 + bob, 4, 2);
        g.fillRect(x + w / 2 - 1, y - 8 + bob, 2, 2);
    }

    /**
     * C3 限时藤门：关闭时画锈红棘藤整门（藤格 + 藤梁 + 棘刺 + 中央暗红烬纹徽记）；
     * 开启时只剩底部 10px 断桩 + 两侧余辉柱（高度随剩余时间缩短）+ 门顶 40×4 倒计时条
     * （剩余 < 800ms 变 `#FF6B4A` 并闪亮顶边）。
     */
    private static void drawTimedGate(Graphics2D g, ExploreSnapshot.TimedGateView tgv, long frame) {
        int x = tgv.x();
        int y = tgv.y();
        int w = tgv.width();
        int h = tgv.height();
        if (!tgv.open()) {
            g.setColor(THORN_GATE_DARK);
            g.fillRect(x, y, w, h);
            for (int yy = 0; yy < h; yy += 8) {
                for (int xx = 0; xx < w; xx += 8) {
                    boolean alt = ((xx / 8 + yy / 8) % 2) == 0;
                    g.setColor(alt ? THORN_GATE_VINE : THORN_GATE_VINE_DARK);
                    g.fillRect(x + xx, y + yy, Math.min(7, w - xx), Math.min(6, h - yy));
                }
            }
            // 藤梁
            for (int yy = 24; yy < h - 8; yy += 48) {
                g.setColor(THORN_GATE_HI);
                g.fillRect(x, y + yy, w, 4);
                g.setColor(THORN_GATE_DARK);
                g.fillRect(x, y + yy + 4, w, 2);
            }
            // 顶 / 两侧棘刺（摆动 2px）
            for (int xx = 2; xx < w; xx += 8) {
                g.setColor(THORN_GATE_THORN);
                g.fillRect(x + xx, y - 4, 4, 6);
            }
            int sway = ((int) (frame / 16)) % 2;
            for (int yy = 20; yy < h - 8; yy += 24) {
                g.setColor(THORN_GATE_THORN);
                g.fillRect(x - 4 + sway * 2, y + yy, 4, 4);
                g.fillRect(x + w - sway * 2, y + yy + 10, 4, 4);
            }
            // 中央 16×18 烬纹徽记（关闭时微闪休眠）
            int bx = x + w / 2 - 8;
            int by = y + h / 2 - 12;
            g.setColor(THORN_GATE_DARK);
            g.fillRect(bx - 1, by - 1, 18, 20);
            g.setColor(THORN_EMBER_OFF);
            g.fillRect(bx, by, 16, 18);
            boolean pulse = ((frame / 20) % 2) == 0;
            g.setColor(pulse ? THORN_GATE_HI : THORN_GATE_VINE);
            g.fillRect(bx + 6, by + 3, 4, 12);
            g.fillRect(bx + 4, by + 5, 8, 8);
            g.setColor(THORN_EMBER_OFF);
            g.fillRect(bx + 7, by + 7, 2, 4);
            g.setColor(THORN_GATE_HI);
            g.fillRect(bx + 3, by + 15, 10, 2);
            return;
        }
        // 开启：底部断桩
        g.setColor(THORN_GATE_DARK);
        g.fillRect(x, y + h - 12, 10, 12);
        g.fillRect(x + w - 10, y + h - 12, 10, 12);
        g.setColor(THORN_GATE_VINE);
        g.fillRect(x, y + h - 12, 10, 3);
        g.fillRect(x + w - 10, y + h - 12, 10, 3);
        g.setColor(THORN_GATE_HI);
        g.fillRect(x + 2, y + h - 9, 2, 8);
        g.fillRect(x + w - 4, y + h - 9, 2, 8);
        // 两侧余辉柱：高度按剩余比例缩短
        double ratio = tgv.openMs() <= 0 ? 0.0 : Math.max(0.0, Math.min(1.0, tgv.remainMs() / tgv.openMs()));
        boolean warn = tgv.remainMs() < 800.0;
        Color glow = warn ? THORN_WARN : THORN_GLOW;
        int colH = Math.max(8, (int) Math.round((h - 48) * ratio));
        int colY = y + h - 12 - colH;
        g.setColor(glow);
        g.fillRect(x + 2, colY, 2, colH);
        g.fillRect(x + w - 4, colY, 2, colH);
        // 门顶 40×4 倒计时条
        int barX = x + 4;
        int barY = y - 16;
        int barW = 40;
        int barH = 4;
        g.setColor(THORN_GATE_DARK);
        g.fillRect(barX - 1, barY - 1, barW + 2, barH + 2);
        g.setColor(THORN_EMBER_OFF);
        g.fillRect(barX, barY, barW, barH);
        int fill = Math.max(1, (int) Math.round(barW * ratio));
        g.setColor(glow);
        g.fillRect(barX, barY, fill, barH);
        if (warn && ((frame / 8) % 2) == 0) {
            g.setColor(THORN_GLOW);
            g.fillRect(barX, barY, fill, 1);
        }
    }

    // ===================== 小地图 + 迷雾 =====================

    /**
     * 右上角小地图：整张世界的房间块缩略图（不随相机滚动）。未探索区为空白深底
     * {@link #MAP_UNKNOWN}；已点亮房间整块填 {@link #MAP_BG} + 描边 + 地面基线，新点亮块
     * 闪边 0.8s；图标只在所在房间已亮时显示；当前视野框与闪烁玩家点始终显示；底部显示探索百分比。
     */
    private static void drawMinimap(Graphics2D g, ExploreSnapshot snap) {
        ExploreLevel level = ExploreCatalog.level(snap.levelNumber());
        ExploreSnapshot.FogView fog = snap.fog();

        // 面板底与描边（圆角用抗锯齿，地图内容仍走像素硬边）
        g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
        g.setColor(new Color(8, 14, 24, 205));
        g.fillRoundRect(MAP_PANEL_X, MAP_PANEL_Y, MAP_PANEL_W, MAP_PANEL_H, 10, 10);
        g.setColor(new Color(0x4E7396));
        g.setStroke(new BasicStroke(1f));
        g.drawRoundRect(MAP_PANEL_X, MAP_PANEL_Y, MAP_PANEL_W, MAP_PANEL_H, 10, 10);
        g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_OFF);

        Shape oldClip = g.getClip();
        g.clipRect(MAP_X, MAP_Y, MAP_W, MAP_H);

        // 1) 房间块（空白底 + 已亮块 + 0.8s 闪边）
        drawRoomBlocks(g, snap, MAP_X, MAP_Y, MAP_W, MAP_H, 1);
        // 2) 图标（所在房间已亮才显示：检查点 / 终点 / 晶石 / 钥匙 / 锁闭闸门）
        drawMapIcons(g, snap, MAP_X, MAP_Y, MAP_W, MAP_H, false);

        // 3) 当前视野框（细白框，标示相机正看向哪一段）
        double sx = MAP_W / (double) level.worldWidth();
        int vx = MAP_X + (int) Math.round(snap.camX() * sx);
        int vw = Math.max(4, (int) Math.round(GameConfig.WORLD_WIDTH * sx));
        g.setColor(MAP_VIEWPORT);
        g.drawRect(vx, MAP_Y, vw, MAP_H - 1);

        // 4) 玩家位置点（闪烁）
        drawPlayerDot(g, snap, MAP_X, MAP_Y, MAP_W, MAP_H, false);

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

    /**
     * 小地图 / 全屏图共用的房间块底图：先填未探索空白底，再按房间画已亮块。
     * 已亮房间块按 {@code x0+inset, y0+inset, w-2*inset, h-2*inset} 填 {@link #MAP_BG}，
     * 内部画 1px 地面基线（世界 y=540 映射）与 1px 描边；相邻已亮块之间自然留
     * {@code 2*inset} 暗缝（小地图 inset=1 → 2px；全屏图 inset=2 → 4px）。
     * 新点亮房间（{@code snap.revealedRoom()}）在 0.8s 内用 {@link #MAP_ROOM_FLASH} 闪边并渐回描边色。
     */
    private static void drawRoomBlocks(Graphics2D g, ExploreSnapshot snap,
                                       int mapX, int mapY, int mapW, int mapH, int inset) {
        ExploreLevel level = ExploreCatalog.level(snap.levelNumber());
        ExploreSnapshot.FogView fog = snap.fog();
        int worldW = level.worldWidth();
        int worldH = GameConfig.WORLD_HEIGHT;

        // 1) 未探索：空白深底，不画格线
        g.setColor(MAP_UNKNOWN);
        g.fillRect(mapX, mapY, mapW, mapH);

        // 2) 已亮房间块
        int groundY = mapY + (int) Math.round(GameConfig.GROUND_TOP * mapH / (double) worldH);
        List<ExploreLevel.Room> rooms = level.rooms();
        for (int i = 0; i < rooms.size(); i++) {
            ExploreLevel.Room room = rooms.get(i);
            if (!isRoomRevealed(fog, level, i)) {
                continue;
            }
            int x0 = mapX + (int) Math.round(room.x() * mapW / (double) worldW);
            int x1 = mapX + (int) Math.round((room.x() + room.width()) * mapW / (double) worldW);
            int rx = x0 + inset;
            int ry = mapY + inset;
            int rw = Math.max(2, (x1 - x0) - 2 * inset);
            int rh = Math.max(2, mapH - 2 * inset);
            g.setColor(MAP_BG);
            g.fillRect(rx, ry, rw, rh);
            // 块内 1px 低对比地面基线
            g.setColor(MAP_GROUND);
            g.fillRect(rx, groundY, rw, 1);
            // 1px 描边（新点亮块 0.8s 闪边渐回）
            g.setColor(roomEdgeColor(snap, i));
            g.drawRect(rx, ry, rw - 1, rh - 1);
        }
    }

    /** 房间块描边色：刚点亮 0.8s 内从 {@link #MAP_ROOM_FLASH} 渐回 {@link #MAP_ROOM_EDGE}。 */
    private static Color roomEdgeColor(ExploreSnapshot snap, int roomIndex) {
        if (snap.revealedRoom() == roomIndex && snap.roomRevealedAtMs() >= 0) {
            double dt = snap.elapsedMs() - snap.roomRevealedAtMs();
            if (dt >= 0 && dt <= ROOM_FLASH_MS) {
                return blendColor(MAP_ROOM_FLASH, MAP_ROOM_EDGE, dt / ROOM_FLASH_MS);
            }
        }
        return MAP_ROOM_EDGE;
    }

    private static Color blendColor(Color from, Color to, double t) {
        double u = Math.max(0, Math.min(1, t));
        return new Color(
                (int) Math.round(from.getRed() + (to.getRed() - from.getRed()) * u),
                (int) Math.round(from.getGreen() + (to.getGreen() - from.getGreen()) * u),
                (int) Math.round(from.getBlue() + (to.getBlue() - from.getBlue()) * u));
    }

    /** 房间是否已点亮（房间块整亮整灭，取房间首列首行格）。 */
    private static boolean isRoomRevealed(ExploreSnapshot.FogView fog, ExploreLevel level, int roomIndex) {
        List<ExploreLevel.Room> rooms = level.rooms();
        if (roomIndex < 0 || roomIndex >= rooms.size()) {
            return false;
        }
        return fog.isExplored(rooms.get(roomIndex).x() / ExploreFog.CELL, 0);
    }

    /** 世界坐标 {@code worldX} 所在房间下标（越界返回 -1）。 */
    private static int roomIndexOf(ExploreLevel level, int worldX) {
        List<ExploreLevel.Room> rooms = level.rooms();
        for (int i = 0; i < rooms.size(); i++) {
            ExploreLevel.Room r = rooms.get(i);
            if (worldX >= r.x() && worldX < r.x() + r.width()) {
                return i;
            }
        }
        return -1;
    }

    /** 世界坐标点 {@code wx} 所在房间是否已亮（越界夹到世界内再找房间）。 */
    private static boolean revealedAt(ExploreSnapshot.FogView fog, ExploreLevel level, int wx) {
        int clamped = Math.max(0, Math.min(level.worldWidth() - 1, wx));
        return isRoomRevealed(fog, level, roomIndexOf(level, clamped));
    }

    /**
     * 地图图标（小地图与全屏图共用，{@code big=false} 小尺寸 / {@code true} 全屏放大版）：
     * 已激活检查点、终点旗、未拾取晶石 / 钥匙、锁闭闸门；只有在所在房间已亮时才显示，
     * 位置沿用世界坐标映射。玩家点与视野框由调用方在图标之后绘制。
     */
    private static void drawMapIcons(Graphics2D g, ExploreSnapshot snap,
                                     int mapX, int mapY, int mapW, int mapH, boolean big) {
        ExploreLevel level = ExploreCatalog.level(snap.levelNumber());
        ExploreSnapshot.FogView fog = snap.fog();
        double sx = mapW / (double) level.worldWidth();
        double sy = mapH / (double) GameConfig.WORLD_HEIGHT;

        // 已激活检查点（未激活不显示）
        for (ExploreSnapshot.CheckpointView cp : snap.checkpoints()) {
            if (!cp.active()) {
                continue;
            }
            int cxw = cp.x() + cp.width() / 2;
            int cyw = cp.y() + cp.height() / 2;
            if (!revealedAt(fog, level, cxw)) {
                continue;
            }
            drawCheckpointMarker(g, mapX + (int) Math.round(cxw * sx), mapY + (int) Math.round(cyw * sy), big);
        }
        // 终点旗
        int goalCx = level.goalX() + ExploreLevel.GOAL_WIDTH / 2;
        if (revealedAt(fog, level, goalCx)) {
            int gx = mapX + (int) Math.round(goalCx * sx);
            int gy = mapY + (int) Math.round(level.goalY() * sy);
            drawGoalMarker(g, gx, gy, big);
        }
        // 未拾取晶石
        for (ExploreSnapshot.PearlView pv : snap.pearls()) {
            if (pv.collected()) {
                continue;
            }
            int cxw = pv.x() + ExploreLevel.PEARL_SIZE / 2;
            int cyw = pv.y() + ExploreLevel.PEARL_SIZE / 2;
            if (!revealedAt(fog, level, cxw)) {
                continue;
            }
            drawPearlMarker(g, mapX + (int) Math.round(cxw * sx), mapY + (int) Math.round(cyw * sy), big);
        }
        // 未拾取钥匙
        for (ExploreSnapshot.KeyView kv : snap.keys()) {
            if (kv.collected()) {
                continue;
            }
            int cxw = kv.x() + ExploreLevel.KEY_WIDTH / 2;
            int cyw = kv.y() + ExploreLevel.KEY_HEIGHT / 2;
            if (!revealedAt(fog, level, cxw)) {
                continue;
            }
            drawKeyMarker(g, mapX + (int) Math.round(cxw * sx), mapY + (int) Math.round(cyw * sy), big);
        }
        // 锁闭闸门
        for (ExploreSnapshot.GateView gv : snap.gates()) {
            if (!gv.locked()) {
                continue;
            }
            int cxw = gv.x() + gv.width() / 2;
            int cyw = gv.y() + gv.height() / 2;
            if (!revealedAt(fog, level, cxw)) {
                continue;
            }
            drawGateMarker(g, mapX + (int) Math.round(cxw * sx), mapY + (int) Math.round(cyw * sy), big);
        }
        // 未破的可破坏藤蔓墙（C2）
        for (ExploreSnapshot.WallView wv : snap.walls()) {
            int cxw = wv.x() + wv.width() / 2;
            int cyw = wv.y() + wv.height() / 2;
            if (!revealedAt(fog, level, cxw)) {
                continue;
            }
            drawWallMarker(g, mapX + (int) Math.round(cxw * sx), mapY + (int) Math.round(cyw * sy), big);
        }
        // C3：压力板（已亮房间才画）
        for (ExploreSnapshot.PlateView pv : snap.plates()) {
            int cxw = pv.x() + pv.width() / 2;
            int cyw = pv.y() + pv.height() / 2;
            if (!revealedAt(fog, level, cxw)) {
                continue;
            }
            drawPlateMarker(g, mapX + (int) Math.round(cxw * sx), mapY + (int) Math.round(cyw * sy), big);
        }
        // C3：限时藤门（关玫红 / 开金色；已亮房间才画）
        for (ExploreSnapshot.TimedGateView gv : snap.timedGates()) {
            int cxw = gv.x() + gv.width() / 2;
            int cyw = gv.y() + gv.height() / 2;
            if (!revealedAt(fog, level, cxw)) {
                continue;
            }
            drawTimedGateMarker(g, mapX + (int) Math.round(cxw * sx), mapY + (int) Math.round(cyw * sy),
                    big, gv.open());
        }
    }

    /** 已激活检查点：旗杆 + 旗面（小地图 1×5 / 3×2；全屏 2×9 / 6×4）。 */
    private static void drawCheckpointMarker(Graphics2D g, int cx, int cy, boolean big) {
        g.setColor(MAP_CHECKPOINT);
        if (big) {
            g.fillRect(cx - 1, cy - 4, 2, 9);
            g.fillRect(cx + 1, cy - 4, 6, 4);
        } else {
            g.fillRect(cx, cy - 2, 1, 5);
            g.fillRect(cx + 1, cy - 2, 3, 2);
        }
    }

    /** 终点旗：旗杆 + 旗面（小地图 1×5 / 4×3；全屏 2×11 / 8×5）。 */
    private static void drawGoalMarker(Graphics2D g, int gx, int gy, boolean big) {
        g.setColor(MAP_GOAL);
        if (big) {
            g.fillRect(gx - 1, gy, 2, 11);
            g.fillRect(gx + 1, gy, 8, 5);
        } else {
            g.fillRect(gx, gy, 1, 5);
            g.fillRect(gx + 1, gy, 4, 3);
        }
    }

    /** 未拾取晶石：菱形（小地图 3×3；全屏 5×5）。 */
    private static void drawPearlMarker(Graphics2D g, int px, int py, boolean big) {
        g.setColor(MAP_PEARL);
        if (big) {
            g.fillRect(px - 2, py, 5, 1);
            g.fillRect(px - 1, py - 1, 3, 3);
            g.fillRect(px, py - 2, 1, 5);
        } else {
            g.fillRect(px - 1, py, 3, 1);
            g.fillRect(px, py - 1, 1, 3);
        }
    }

    /** 未拾取钥匙：圆环 + 杆（小地图 2×2 + 1×3；全屏 3×3 + 2×5）。 */
    private static void drawKeyMarker(Graphics2D g, int kx, int ky, boolean big) {
        g.setColor(MAP_KEY);
        if (big) {
            g.fillRect(kx - 1, ky - 3, 3, 3);
            g.fillRect(kx - 1, ky, 2, 5);
        } else {
            g.fillRect(kx, ky - 2, 2, 2);
            g.fillRect(kx, ky, 1, 3);
        }
    }

    /** 锁闭闸门：锁梁 + 锁体（小地图 3×2 + 3×4；全屏 5×3 + 6×6）。 */
    private static void drawGateMarker(Graphics2D g, int gx, int gy, boolean big) {
        g.setColor(MAP_GATE);
        if (big) {
            g.fillRect(gx - 2, gy - 4, 5, 3);
            g.fillRect(gx - 3, gy - 1, 6, 6);
        } else {
            g.fillRect(gx - 1, gy - 3, 3, 2);
            g.fillRect(gx - 1, gy - 1, 3, 4);
        }
    }

    /** 可破坏藤蔓墙：左右两块藤格带中缝（小地图 3×3；全屏 6×6）。 */
    private static void drawWallMarker(Graphics2D g, int wx, int wy, boolean big) {
        g.setColor(MAP_WALL);
        if (big) {
            g.fillRect(wx - 3, wy - 3, 3, 6);
            g.fillRect(wx + 1, wy - 3, 3, 6);
        } else {
            g.fillRect(wx - 1, wy - 1, 1, 3);
            g.fillRect(wx + 1, wy - 1, 1, 3);
        }
    }

    /** 压力板：贴地扁条（小地图 3×2；全屏 5×3）。 */
    private static void drawPlateMarker(Graphics2D g, int px, int py, boolean big) {
        g.setColor(MAP_PLATE);
        if (big) {
            g.fillRect(px - 2, py - 1, 5, 3);
        } else {
            g.fillRect(px - 1, py - 1, 3, 2);
        }
    }

    /** 限时藤门：双立柱 + 顶梁的门形；关玫红 / 开金色（小地图 4×5；全屏 6×8）。 */
    private static void drawTimedGateMarker(Graphics2D g, int gx, int gy, boolean big, boolean open) {
        g.setColor(open ? MAP_TIMED_GATE_OPEN : MAP_TIMED_GATE);
        if (big) {
            g.fillRect(gx - 3, gy - 4, 6, 2);
            g.fillRect(gx - 3, gy - 4, 2, 8);
            g.fillRect(gx + 1, gy - 4, 2, 8);
        } else {
            g.fillRect(gx - 2, gy - 3, 4, 1);
            g.fillRect(gx - 2, gy - 3, 1, 5);
            g.fillRect(gx + 1, gy - 3, 1, 5);
        }
    }

    /** 玩家位置点（闪烁）：小地图 3×3 闪点 + 深色描边；全屏 5×5 闪点 + 深色描边。 */
    private static void drawPlayerDot(Graphics2D g, ExploreSnapshot snap,
                                      int mapX, int mapY, int mapW, int mapH, boolean big) {
        ExploreLevel level = ExploreCatalog.level(snap.levelNumber());
        FrameSnapshot.PlayerView pv = snap.player();
        int worldW = level.worldWidth();
        int worldH = GameConfig.WORLD_HEIGHT;
        int pcx = Math.max(0, Math.min(worldW - 1, pv.x() + pv.width() / 2));
        int pcy = Math.max(0, Math.min(worldH - 1, pv.y() + pv.height() / 2));
        int px = mapX + (int) Math.round(pcx * mapW / (double) worldW);
        int py = mapY + (int) Math.round(pcy * mapH / (double) worldH);
        boolean bright = ((snap.frameIndex() / 10) % 2) == 0;
        int outline = big ? 3 : 2;
        int dot = big ? 2 : 1;
        g.setColor(MAP_PLAYER_BG);
        g.fillRect(px - outline, py - outline, outline * 2 + 1, outline * 2 + 1);
        g.setColor(bright ? Color.WHITE : MAP_PLAYER_DIM);
        g.fillRect(px - dot, py - dot, dot * 2 + 1, dot * 2 + 1);
    }

    // ===================== Tab 全屏地图 =====================

    /**
     * Tab 全屏地图：暗幕 + 居中大面板，按房间块画出整关——未探索空白底、已亮房间块 + 顶部
     * 房间名 + 放大版图标（检查点 / 终点 / 晶石 / 钥匙 / 锁闭闸门）、视野框与玩家点，
     * 下方图例、统计（已发现 n/3 个区域）与说明。调用方负责暂停游戏并把它叠在 {@link #draw} 之上。
     */
    public static void drawFullMap(Graphics2D g, ExploreSnapshot snap) {
        if (snap == null) {
            return;
        }
        ExploreLevel level = ExploreCatalog.level(snap.levelNumber());
        ExploreSnapshot.FogView fog = snap.fog();
        int worldW = level.worldWidth();

        // 暗幕 + 面板
        g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_OFF);
        g.setColor(new Color(4, 8, 14, 208));
        g.fillRect(0, 0, GameConfig.WORLD_WIDTH, GameConfig.WORLD_HEIGHT);
        g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
        g.setColor(new Color(10, 18, 30, 242));
        g.fillRoundRect(FULL_PANEL_X, FULL_PANEL_Y, FULL_PANEL_W, FULL_PANEL_H, 16, 16);
        g.setColor(new Color(0x4E7396));
        g.setStroke(new BasicStroke(1.5f));
        g.drawRoundRect(FULL_PANEL_X, FULL_PANEL_Y, FULL_PANEL_W, FULL_PANEL_H, 16, 16);
        g.setStroke(new BasicStroke(1f));
        g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_OFF);
        g.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);

        // 标题行
        g.setFont(FONT_HUD);
        g.setColor(Color.WHITE);
        g.drawString("探索闯关 · 第 " + snap.levelNumber() + " 关 · " + snap.levelName() + " · 全图", 80, 84);
        g.setFont(FONT_SMALL);
        g.setColor(new Color(0xBFD3E6));
        String right = "探索 " + fog.percent() + "% · 用时 " + GameRenderer.oneDecimal(snap.elapsedMs() / 1000.0) + " 秒";
        FontMetrics fm = g.getFontMetrics();
        g.drawString(right, 720 - fm.stringWidth(right), 84);

        double sx = FULL_MAP_W / (double) worldW;
        Shape oldClip = g.getClip();
        g.clipRect(FULL_MAP_X, FULL_MAP_Y, FULL_MAP_W, FULL_MAP_H);

        // 1) 房间块（空白底 + 已亮块 + 0.8s 闪边）+ 已亮块顶部房间名 + 放大版图标
        drawRoomBlocks(g, snap, FULL_MAP_X, FULL_MAP_Y, FULL_MAP_W, FULL_MAP_H, 2);
        drawRoomNames(g, snap);
        drawMapIcons(g, snap, FULL_MAP_X, FULL_MAP_Y, FULL_MAP_W, FULL_MAP_H, true);

        // 2) 当前视野框与闪烁玩家点
        int vx = FULL_MAP_X + (int) Math.round(snap.camX() * sx);
        int vw = Math.max(8, (int) Math.round(GameConfig.WORLD_WIDTH * sx));
        g.setColor(MAP_VIEWPORT);
        g.drawRect(vx, FULL_MAP_Y, vw, FULL_MAP_H - 1);
        drawPlayerDot(g, snap, FULL_MAP_X, FULL_MAP_Y, FULL_MAP_W, FULL_MAP_H, true);

        g.setClip(oldClip);
        // 地图边框
        g.setColor(new Color(0x3D6284));
        g.drawRect(FULL_MAP_X - 1, FULL_MAP_Y - 1, FULL_MAP_W + 2, FULL_MAP_H + 2);

        // 图例（按关卡动态：只列本关用得到的机制标记，避免 9 项超宽）
        g.setFont(FONT_SMALL);
        int lx = 84;
        lx = drawLegendItem(g, lx, 384, Color.WHITE, "玩家");
        lx = drawLegendItem(g, lx, 384, MAP_CHECKPOINT, "已激活检查点");
        lx = drawLegendItem(g, lx, 384, MAP_GOAL, "终点旗");
        lx = drawLegendItem(g, lx, 384, MAP_PEARL, "晶石");
        if (!snap.keys().isEmpty()) {
            lx = drawLegendItem(g, lx, 384, MAP_KEY, "钥匙");
            lx = drawLegendItem(g, lx, 384, MAP_GATE, "藤蔓闸门");
        }
        if (snap.wallsTotal() > 0) {
            lx = drawLegendItem(g, lx, 384, MAP_WALL, "可破坏藤蔓墙");
        }
        if (!snap.timedGates().isEmpty()) {
            lx = drawLegendItem(g, lx, 384, MAP_TIMED_GATE, "限时藤门");
            lx = drawLegendItem(g, lx, 384, MAP_PLATE, "压力板");
        }
        drawLegendRoomItem(g, lx, 384);

        // 统计与说明
        g.setColor(new Color(0xBFD3E6));
        drawCentered(g, fullMapStatText(snap, level), 400, 416);
        g.setColor(new Color(0xFFE066));
        drawCentered(g, "空白 = 尚未发现的区域", 400, 444);
        g.setColor(new Color(0xBFD3E6));
        drawCentered(g, "Tab / Esc 关闭地图（游戏已暂停）", 400, 502);
        g.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_OFF);
    }

    /** HUD 第三行藤蔓墙进度文案（无墙关卡返回 ""，包可见供测试断言）。 */
    static String wallHudText(ExploreSnapshot snap) {
        if (snap == null || snap.wallsTotal() <= 0) {
            return "";
        }
        return "藤蔓墙 " + snap.wallsBroken() + "/" + snap.wallsTotal();
    }

    /**
     * HUD 提示位（y=106）文案：钥匙 &gt; 闸门 &gt; 破墙 &gt; 命中墙 &gt; 撞墙 &gt; 踩板开门 &gt; 棘门挡路，
     * 同位置互斥（近战前冲会把人顶到墙上，同一帧既命中又撞墙，所以命中优先级要高于撞墙，
     * 否则「藤蔓墙松动了」永远被「藤蔓墙挡路」盖住；踩板开门优先于棘门挡路，否则撞门后
     * 回头踩板的 1 秒多里会一直显示「棘门紧闭」）；没有提示时返回 ""。包可见供测试断言。
     */
    static String hudHintText(ExploreSnapshot snap) {
        if (snap == null) {
            return "";
        }
        double elapsed = snap.elapsedMs();
        if (snap.keyTakenAtMs() >= 0 && elapsed - snap.keyTakenAtMs() <= 2000.0) {
            return "已取得钥匙 —— 藤蔓闸门开启";
        }
        if (snap.gateBlockedAtMs() >= 0 && elapsed - snap.gateBlockedAtMs() <= 1600.0) {
            return "藤蔓闸门紧闭 —— 先去找钥匙";
        }
        if (snap.wallBrokenAtMs() >= 0 && elapsed - snap.wallBrokenAtMs() <= 2000.0) {
            return "藤蔓墙已破开 —— 路通了";
        }
        if (snap.wallHitAtMs() >= 0 && elapsed - snap.wallHitAtMs() <= 1200.0
                && snap.wallsBroken() < snap.wallsTotal()) {
            return "藤蔓墙松动了 —— 继续攻击";
        }
        if (snap.wallBlockedAtMs() >= 0 && elapsed - snap.wallBlockedAtMs() <= 1600.0) {
            return "藤蔓墙挡路 —— 按 J 攻击破开";
        }
        if (snap.platePressedAtMs() >= 0 && elapsed - snap.platePressedAtMs() <= 1800.0) {
            return "棘门已开启 —— 快通过";
        }
        if (snap.timedGateBlockedAtMs() >= 0 && elapsed - snap.timedGateBlockedAtMs() <= 1600.0) {
            return "棘门紧闭 —— 踩上压力板开门";
        }
        return "";
    }

    /** 提示位颜色：与 {@link #hudHintText} 的优先级分支一一对应。 */
    private static Color hudHintColor(ExploreSnapshot snap) {
        double elapsed = snap.elapsedMs();
        if (snap.keyTakenAtMs() >= 0 && elapsed - snap.keyTakenAtMs() <= 2000.0) {
            return new Color(0xFFD24A);
        }
        if (snap.gateBlockedAtMs() >= 0 && elapsed - snap.gateBlockedAtMs() <= 1600.0) {
            return new Color(0xFF9A6C);
        }
        if (snap.wallBrokenAtMs() >= 0 && elapsed - snap.wallBrokenAtMs() <= 2000.0) {
            return new Color(0x8FD05F);
        }
        if (snap.wallHitAtMs() >= 0 && elapsed - snap.wallHitAtMs() <= 1200.0
                && snap.wallsBroken() < snap.wallsTotal()) {
            return new Color(0xBFE6FF);
        }
        if (snap.wallBlockedAtMs() >= 0 && elapsed - snap.wallBlockedAtMs() <= 1600.0) {
            return new Color(0xFF9A6C);
        }
        if (snap.platePressedAtMs() >= 0 && elapsed - snap.platePressedAtMs() <= 1800.0) {
            return new Color(0x8FD05F);
        }
        return new Color(0xFF9A6C);
    }

    /** HUD 第三行武器文案（包可见供测试断言）：短刃 → "短刃"；短弓 → "短弓 · 箭 12/12"。 */
    static String weaponHudText(ExploreSnapshot snap) {
        ExploreSnapshot.WeaponView wv = snap == null ? null : snap.weapon();
        if (wv == null || wv.weapon() == null) {
            return "";
        }
        String text = wv.weapon().label();
        if (wv.quiver() > 0) {
            text += " · 箭 " + wv.ammo() + "/" + wv.quiver();
        }
        return text;
    }

    /** 全屏地图统计行：已发现房间数（动态取 rooms.size()）/ 探索百分比 / 晶石 / 钥匙 / 金币（包可见供测试断言）。 */
    static String fullMapStatText(ExploreSnapshot snap, ExploreLevel level) {
        ExploreSnapshot.FogView fog = snap.fog();
        int revealedRooms = 0;
        for (int i = 0; i < level.rooms().size(); i++) {
            if (isRoomRevealed(fog, level, i)) {
                revealedRooms++;
            }
        }
        int keyCollected = 0;
        for (ExploreSnapshot.KeyView kv : snap.keys()) {
            if (kv.collected()) {
                keyCollected++;
            }
        }
        StringBuilder stat = new StringBuilder();
        stat.append("已发现 ").append(revealedRooms).append("/").append(level.rooms().size()).append(" 个区域")
                .append(" · 探索 ").append(fog.percent()).append("%")
                .append(" · 晶石 ").append(snap.pearlsCollected()).append("/").append(snap.pearlsTotal());
        if (!snap.keys().isEmpty()) {
            stat.append(" · 钥匙 ").append(keyCollected).append("/").append(snap.keys().size());
        }
        if (snap.wallsTotal() > 0) {
            stat.append(" · 藤蔓墙 ").append(snap.wallsBroken()).append("/").append(snap.wallsTotal());
        }
        if (!snap.timedGates().isEmpty()) {
            int open = 0;
            for (ExploreSnapshot.TimedGateView gv : snap.timedGates()) {
                if (gv.open()) {
                    open++;
                }
            }
            stat.append(" · 棘门 ").append(open).append("/").append(snap.timedGates().size()).append(" 开启");
        }
        stat.append(" · 金币 ").append(snap.coinsCollected()).append("/").append(snap.coinsTotal());
        return stat.toString();
    }

    /** 全屏地图：已亮房间块顶部居中标出房间名（未探索块不显示名称）。 */
    private static void drawRoomNames(Graphics2D g, ExploreSnapshot snap) {
        ExploreLevel level = ExploreCatalog.level(snap.levelNumber());
        ExploreSnapshot.FogView fog = snap.fog();
        int worldW = level.worldWidth();
        g.setFont(FONT_SMALL);
        g.setColor(MAP_ROOM_NAME);
        List<ExploreLevel.Room> rooms = level.rooms();
        for (int i = 0; i < rooms.size(); i++) {
            ExploreLevel.Room room = rooms.get(i);
            if (!isRoomRevealed(fog, level, i)) {
                continue;
            }
            int x0 = FULL_MAP_X + (int) Math.round(room.x() * FULL_MAP_W / (double) worldW);
            int x1 = FULL_MAP_X + (int) Math.round((room.x() + room.width()) * FULL_MAP_W / (double) worldW);
            drawCentered(g, room.name(), (x0 + x1) / 2, FULL_MAP_Y + 18);
        }
    }

    private static int drawLegendItem(Graphics2D g, int x, int baseline, Color color, String label) {
        g.setColor(color);
        g.fillRect(x, baseline - 9, 8, 8);
        g.setColor(new Color(0xBFD3E6));
        g.drawString(label, x + 13, baseline);
        return x + 13 + g.getFontMetrics().stringWidth(label) + 18;
    }

    /** 图例：已发现区域（房间块填色 + 描边）。 */
    private static int drawLegendRoomItem(Graphics2D g, int x, int baseline) {
        g.setColor(MAP_BG);
        g.fillRect(x, baseline - 9, 8, 8);
        g.setColor(MAP_ROOM_EDGE);
        g.drawRect(x, baseline - 9, 7, 7);
        g.setColor(MAP_ROOM_NAME);
        String label = "已发现区域";
        g.drawString(label, x + 13, baseline);
        return x + 13 + g.getFontMetrics().stringWidth(label) + 18;
    }

    private static void drawCentered(Graphics2D g, String text, int cx, int baseline) {
        FontMetrics fm = g.getFontMetrics();
        g.drawString(text, cx - fm.stringWidth(text) / 2, baseline);
    }
}
