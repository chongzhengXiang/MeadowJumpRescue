package mygame.view;

import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.Font;
import java.awt.FontMetrics;
import java.awt.Graphics2D;
import java.awt.Rectangle;
import java.awt.RenderingHints;
import java.awt.geom.AffineTransform;
import java.awt.image.BufferedImage;
import java.util.List;
import java.util.Locale;
import mygame.controller.FrameSnapshot;
import mygame.model.EnemyKind;
import mygame.model.GameConfig;
import mygame.model.GameMode;
import mygame.model.LevelCatalog;
import mygame.model.StageGoal;
import mygame.view.scene.SceneArt;
import mygame.view.scene.SceneTheme;
import mygame.view.scene.Scenes;

/**
 * 场景像素绘制 + HUD（视图层）：场景背景、主题化地面与平台由 {@code mygame.view.scene} 包
 * 按 {@code SceneTheme} 提供（关卡模式按关号固定、其他模式每局随机）；本类负责金币、四类障碍、
 * 石球、玩家与粒子、以及顶部 HUD。
 *
 * <p>全部美术由代码绘制，不引入图片素材：每个场景主题的静态背景、地面与平台、前景条
 * 都在首次使用时离屏预渲染并缓存，每帧只做 drawImage 与少量粒子绘制，性能开销可忽略。
 * 障碍与石球配色集中在本类常量中；角色 15 色色板在 {@link PlayerArt}，皮肤覆盖见 {@link Skins}。</p>
 */
public final class GameRenderer {

    // ===================== 障碍 / 石球配色 =====================
    private static final int BAT_DARK = 0x2A1B36, BAT_BODY = 0x6A4690, BAT_WING = 0x4B2E6B,
            BAT_WING_HI = 0x9A6FC2, BAT_EDGE = 0xC8AAE8, BAT_EYE = 0xFFE066, BAT_EYE_HI = 0xFBF7F2;
    private static final int TUR_OUTLINE = 0x1E2A18, TUR_SHELL_DARK = 0x3C7A32, TUR_SKIN = 0x57A043,
            TUR_HI = 0x8FD05F, TUR_SHADE = 0x2A5424, TUR_FOOT = 0xA9CC5C, TUR_BELLY = 0xD3E88A,
            TUR_EYE = 0x1A1517, TUR_WHITE = 0xFBF7F2;
    private static final int SLI_OUTLINE = 0x1D4A5C, SLI_DARK = 0x2E8299, SLI_BODY = 0x4FB8D4,
            SLI_HI = 0xBDF0FA, SLI_EYE = 0x12233B, SLI_WHITE = 0xFBF7F2;
    private static final int HOG_SHADE = 0x3A2416, HOG_DARK = 0x5C3A20, HOG_SPIKE = 0xA0632A,
            HOG_SPIKE_HI = 0xC98B4A, HOG_BODY = 0xE8C48E, HOG_BELLY = 0xF7E2BC, HOG_EYE = 0x1A1517,
            HOG_OUTLINE = 0x2A1B12;
    private static final int BALL_OUTLINE = 0x22272F, BALL_DARK = 0x4B5563, BALL_BODY = 0x6B7280,
            BALL_LIGHT = 0x9CA3AF, BALL_HI = 0xD1D5DB;

    /** 场景背景色（夜空）。 */
    public static final int BACKGROUND = 0x12233B;

    /** 幽灵残影的不透明度（0..1）：半透明但清晰可辨，与真身区分。 */
    public static final float GHOST_ALPHA = 0.38f;

    // ===================== 障碍点阵 =====================
    private static final String[] BAT_A = {
            ".WW..........WW.",
            "WWWW........WWWW",
            "WwwWW..oo..WWwwW",
            ".WwwwWoPPoWwwwW.",
            "..WwwWPPPPWwwW..",
            "...WwwePPewwW...",
            "....WwPPPPwW....",
            ".....WpPPpW.....",
            "......oPPo......",
            ".......oo......."};

    private static final String[] BAT_B = {
            ".....oo..oo.....",
            ".....oPPPPo.....",
            ".....oPPPPo.....",
            ".....oePPeo.....",
            "..W..oePPeo..W..",
            ".WwW.oPPPPo.WwW.",
            "WwwwWWpPPpWWwwwW",
            "WwwwW..oo..WwwwW",
            ".WWW........WWW.",
            "................"};

    private static final String[] TURTLE_ART = {
            "....LLLLLLLL........",
            "..LLggggggggLL......",
            ".LggLLggggLLggL.....",
            ".gggLLggggLLgggg....",
            ".gggggLLLLggggmsss..",
            ".GGggggggggggGGgsSs.",
            "..GGGGGGGGGGGGGGsees",
            "...sss..ssss..ss.oo.",
            "...sss..ssss..ss....",
            "..sssss.sssss.ss....",
            "..ooooo.ooooo.oo....",
            "...................."};

    private static final String[] SLIME_ART = {
            ".....TTTT.....",
            "...TTTTTTTT...",
            "..TTWWTTTTTT..",
            ".TTWWTTTTTTTT.",
            ".TTTTTTTTTTTT.",
            ".TTeWWTTTeWWT.",
            ".TTeeTTTTTeeT.",
            ".TTTTTmmTTTTT.",
            ".TTTTTTTTTTTT.",
            "..oooooooooo.."};

    private static final String[] HEDGEHOG_ART = {
            "..k..k..k..k....",
            ".kKk.kKk.kKk.k..",
            "kKpKKKpKKKpKKKk.",
            "KppKKppKKppKKppk",
            "KpKKKKpKKpKKKbbb",
            "KKppKKppKKKKbBbb",
            "kKKKKKKKKKKbbeBb",
            "kKKKKKKKKKbbbbbn",
            ".kKKKKKKKbbbbbb.",
            "..kKKKKkbbbbbb..",
            "..bbbb..bbbb....",
            "..oooo..oooo...."};

    private static final String[] BALL_ART = {
            "....dddddd....",
            "..ddmmmmmmdd..",
            ".dmmmlllllmmd.",
            ".dmmllhhllmmd.",
            "dmmlllhhlllmmd",
            "dmmllllllllmmd",
            "dmllllllllllmd",
            "dmllllllllllmd",
            "dmmllllllllmmd",
            ".dmmllllllmmd.",
            ".ddmmmmmmmmdd.",
            "..dddmmmmddd..",
            "....dddddd....",
            ".............."};

    private static final Font FONT_HUD = new Font("Microsoft YaHei", Font.BOLD, 15);
    private static final Font FONT_SMALL = new Font("Microsoft YaHei", Font.PLAIN, 12);

    private GameRenderer() {
        throw new AssertionError("GameRenderer is a utility class");
    }

    // ===================== 对外绘制入口 =====================

    /** 只画场景（供结算 / 浮层把游戏画面垫在底下）。 */
    public static void drawScene(Graphics2D g, FrameSnapshot snap) {
        g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_OFF);
        // 震屏：整幅场景按剩余帧数偏移若干像素；HUD 在 draw() 里另画，不跟着抖
        AffineTransform shakeSaved = ScreenShake.push(g, snap.frameIndex(), snap.shakeFrames());
        // 静态底图：场景主题背景 + 该平台布局的地面与平台（均离屏缓存，只做贴图）
        SceneTheme scene = Scenes.forSnapshot(snap);
        Scenes.paintBase(g, scene, Scenes.layoutOf(snap));

        // 金币：先托一层金色柔光，再画像素金币
        int coinIndex = 0;
        for (FrameSnapshot.CoinView c : snap.coins()) {
            SceneArt.coinGlow(g, c.x(), c.y(), snap.frameIndex(), coinIndex * 1.7);
            drawCoin(g, c.x(), c.y());
            coinIndex++;
        }
        // 石球
        for (FrameSnapshot.BallView b : snap.balls()) {
            drawArt(g, BALL_ART, (ch) -> switch (ch) {
                case 'o' -> BALL_OUTLINE;
                case 'd' -> BALL_DARK;
                case 'm' -> BALL_BODY;
                case 'l' -> BALL_LIGHT;
                case 'h' -> BALL_HI;
                default -> 0;
            }, b.x(), b.y(), false, 1.0f);
        }
        // 障碍（预警中的画落点闪烁标记）
        for (FrameSnapshot.EnemyView e : snap.enemies()) {
            if (!e.spawned()) {
                drawWarningMarker(g, e, snap.frameIndex());
            } else {
                drawEnemy(g, e);
            }
        }
        // 粒子
        for (FrameSnapshot.ParticleView p : snap.particles()) {
            float ratio = Math.max(0f, Math.min(1f, p.lifeRatio()));
            g.setColor(new Color(p.tint()));
            g.fillRect(p.x(), p.y(), Math.max(2, Math.round(6 * ratio)), Math.max(2, Math.round(6 * ratio)));
        }
        // 玩家（皮肤只改外观：身后层特效 → 点阵小兔 → 身前层特效，全部无状态按帧号推算）
        FrameSnapshot.PlayerView pv = snap.player();
        Skin skin = Skins.current();
        long tick = snap.frameIndex();
        // 幽灵回放：上一局最佳记录的半透明残影，画在真身之前（会被真身盖住）
        FrameSnapshot.GhostView ghost = snap.ghost();
        if (ghost != null) {
            PlayerArt.draw(g, ghost.x(), ghost.y(), mygame.model.Player.Pose.values()[ghost.pose()],
                    ghost.facingLeft(), GHOST_ALPHA, skin, tick);
        }
        SkinFx.drawBehind(g, snap, skin);
        float alpha = 1.0f;
        if (pv.invincible() && !pv.flashOn()) {
            alpha = 0.3f;
        }
        PlayerArt.draw(g, pv.x(), pv.y(), mygame.model.Player.Pose.values()[pv.pose()],
                pv.facingLeft(), alpha, skin, tick);
        SkinFx.drawFront(g, snap, skin);

        // 空中粒子（萤火 / 飘雪 / 花瓣 / 余烬）→ 前景条（草叶 / 角落枝叶）→ 四角暗角
        Scenes.paintAir(g, scene, tick);
        Scenes.paintForeground(g, scene, tick);
        Scenes.paintVignette(g);
        g.setTransform(shakeSaved);
    }

    /** 画场景 + HUD。{@code bestText} 为该模式最高记录文案（小字显示在最右）。 */
    public static void draw(Graphics2D g, FrameSnapshot snap, String bestText) {
        drawScene(g, snap);
        drawHud(g, snap, bestText);
    }

    // ===================== 场景元素 =====================

    static void drawCoin(Graphics2D g, int x, int y) {
        Color gold = new Color(0xF2C94C);
        Color dark = new Color(0xB8862B);
        Color hi = new Color(0xFFF1A8);
        // 外形（像素圆角：十字叠块）
        g.setColor(dark);
        g.fillRect(x + 10, y + 2, 16, 32);
        g.fillRect(x + 2, y + 10, 32, 16);
        g.setColor(gold);
        g.fillRect(x + 10, y + 4, 16, 28);
        g.fillRect(x + 4, y + 10, 28, 16);
        // 内环
        g.setColor(dark);
        g.fillRect(x + 13, y + 12, 10, 12);
        g.setColor(gold);
        g.fillRect(x + 15, y + 14, 6, 8);
        // 高光
        g.setColor(hi);
        g.fillRect(x + 10, y + 8, 4, 6);
    }

    static void drawWarningMarker(Graphics2D g, FrameSnapshot.EnemyView e, long frameIndex) {
        // 每 4 帧闪烁一次
        if (((frameIndex / 4) % 2) != 0) {
            return;
        }
        g.setColor(new Color(0xFFE066));
        g.setStroke(new BasicStroke(2f));
        g.drawRect(e.x() - 2, e.y() - 2, e.width() + 4, e.height() + 4);
        // 落点中心画一个向下的小箭头
        int cx = e.x() + e.width() / 2;
        int cy = e.y() + e.height() / 2;
        g.fillRect(cx - 2, cy - 8, 4, 12);
        g.fillRect(cx - 6, cy + 2, 12, 3);
        g.fillRect(cx - 4, cy + 5, 8, 3);
        g.fillRect(cx - 2, cy + 8, 4, 3);
        g.setStroke(new BasicStroke(1f));
    }

    static void drawEnemy(Graphics2D g, FrameSnapshot.EnemyView e) {
        EnemyKind kind = e.kind();
        switch (kind) {
            case BAT -> drawArt(g, e.frame() % 2 == 0 ? BAT_A : BAT_B, (ch) -> switch (ch) {
                case 'o' -> BAT_DARK;
                case 'P' -> BAT_BODY;
                case 'p' -> BAT_WING;
                case 'w' -> BAT_WING_HI;
                case 'W' -> BAT_EDGE;
                case 'e' -> BAT_EYE;
                case 'f' -> BAT_EYE_HI;
                default -> 0;
            }, e.x(), e.y(), e.facingLeft(), 1.0f);
            case TURTLE -> drawArt(g, TURTLE_ART, (ch) -> switch (ch) {
                case 'o', 'm' -> TUR_OUTLINE;
                case 'G' -> TUR_SHELL_DARK;
                case 'g' -> TUR_SKIN;
                case 'L' -> TUR_HI;
                case 'k' -> TUR_SHADE;
                case 's' -> TUR_FOOT;
                case 'S' -> TUR_BELLY;
                case 'e' -> TUR_EYE;
                case 'w' -> TUR_WHITE;
                default -> 0;
            }, e.x(), e.y(), e.facingLeft(), e.shell() ? 0.65f : 1.0f);
            case SLIME -> drawArt(g, SLIME_ART, (ch) -> switch (ch) {
                case 'o' -> SLI_OUTLINE;
                case 't' -> SLI_DARK;
                case 'T' -> SLI_BODY;
                case 'W' -> SLI_HI;
                case 'e' -> SLI_EYE;
                case 'w' -> SLI_WHITE;
                case 'm' -> SLI_OUTLINE;
                default -> 0;
            }, e.x(), e.y(), e.facingLeft(), 1.0f);
            case HEDGEHOG -> drawArt(g, HEDGEHOG_ART, (ch) -> switch (ch) {
                case 'k' -> HOG_SHADE;
                case 'K' -> HOG_DARK;
                case 'p' -> HOG_SPIKE;
                case 'P' -> HOG_SPIKE_HI;
                case 'b' -> HOG_BODY;
                case 'B' -> HOG_BELLY;
                case 'e', 'n' -> HOG_EYE;
                case 'o' -> HOG_OUTLINE;
                default -> 0;
            }, e.x(), e.y(), e.facingLeft(), 1.0f);
        }
    }

    /** 字符点阵绘制：每个逻辑像素画 2×2 屏幕像素；支持水平镜像与透明度。 */
    static void drawArt(Graphics2D g, String[] art, Palette palette,
                        int x, int y, boolean facingLeft, float alpha) {
        java.awt.Composite old = g.getComposite();
        if (alpha < 0.999f) {
            g.setComposite(java.awt.AlphaComposite.getInstance(java.awt.AlphaComposite.SRC_OVER, alpha));
        }
        for (int r = 0; r < art.length; r++) {
            String line = art[r];
            int w = line.length();
            for (int c = 0; c < w; c++) {
                char ch = line.charAt(c);
                if (ch == '.') {
                    continue;
                }
                int rgb = palette.rgb(ch);
                if (rgb == 0) {
                    continue;
                }
                int col = facingLeft ? (w - 1 - c) : c;
                g.setColor(new Color(rgb));
                g.fillRect(x + col * 2, y + r * 2, 2, 2);
            }
        }
        g.setComposite(old);
    }

    interface Palette {
        int rgb(char ch);
    }

    // ===================== HUD =====================

    private static void drawHud(Graphics2D g, FrameSnapshot snap, String bestText) {
        GameMode mode = snap.mode();
        g.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);

        // 左上：模式名（关卡模式为“第 N 关 · 名称”）
        g.setFont(FONT_HUD);
        g.setColor(Color.WHITE);
        String modeTitle = mode.isLevelMode()
                ? "第 " + snap.stageNumber() + " 关 · " + snap.stageName()
                : mode.displayName() + " · " + Scenes.forSnapshot(snap).name();
        g.drawString(modeTitle, 14, 24);

        // 幽灵回放提示：紧跟模式名，告诉玩家场上的半透明残影是"上一局最佳记录"
        if (snap.ghost() != null) {
            FontMetrics tfm = g.getFontMetrics();
            g.setFont(FONT_SMALL);
            g.setColor(new Color(0x8FD0FF));
            g.drawString("幽灵同屏", 14 + tfm.stringWidth(modeTitle) + 10, 22);
            g.setFont(FONT_HUD);
            g.setColor(Color.WHITE);
        }

        // 中部：当前金币数
        String coinText = "金币 " + snap.coinsCollected();
        FontMetrics fm = g.getFontMetrics();
        g.drawString(coinText, 400 - fm.stringWidth(coinText) / 2, 24);

        // 最右：该模式的最高记录（小字）
        g.setFont(FONT_SMALL);
        g.setColor(new Color(0xBFD3E6));
        if (bestText != null && !bestText.isBlank()) {
            FontMetrics sfm = g.getFontMetrics();
            g.drawString(bestText, 786 - sfm.stringWidth(bestText), 20);
        }

        // 右侧状态：按模式切换
        g.setFont(FONT_HUD);
        switch (mode) {
            case TIMED -> {
                g.setColor(Color.WHITE);
                String text = "剩余 " + oneDecimal(snap.remainingMs() / 1000.0) + " 秒";
                rightText(g, text, 786, 44);
                drawProgressBar(g, 620, 52, 166, 7, snap.remainingMs() / 30000.0);
            }
            case SURVIVAL -> {
                drawHearts(g, 786, 26, snap.lives(), mode.initialLives());
                g.setColor(Color.WHITE);
                String text = "存活 " + (int) Math.floor(Math.max(0, snap.elapsedMs()) / 1000.0) + " 秒";
                rightText(g, text, 690, 44);
            }
            case ENDLESS -> {
                g.setColor(Color.WHITE);
                rightText(g, "∞", 786, 46);
            }
            case LEVELS -> {
                drawHearts(g, 786, 26, snap.lives(), mode.initialLives());
                g.setColor(Color.WHITE);
                String text = "剩余 " + oneDecimal(snap.remainingMs() / 1000.0) + " 秒";
                rightText(g, text, 690, 44);
                drawProgressBar(g, 620, 52, 166, 7, snap.remainingMs() / (stageLimitMs(snap)));
                // 目标进度（顶部中央第二行）
                String progress = goalProgressText(snap);
                g.setColor(new Color(0xFFE066));
                FontMetrics gfm = g.getFontMetrics();
                g.drawString(progress, 400 - gfm.stringWidth(progress) / 2, 48);
                if (snap.targetReached()) {
                    String hint = "已达标 · Enter 结算 · 收满金币自动过关";
                    g.setColor(new Color(0x8FD05F));
                    g.drawString(hint, 400 - gfm.stringWidth(hint) / 2, 72);
                }
            }
        }
        g.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_OFF);
    }

    private static double stageLimitMs(FrameSnapshot snap) {
        try {
            return LevelCatalog.stage(snap.stageNumber()).timeLimitSeconds() * 1000.0;
        } catch (RuntimeException e) {
            return 1000.0;
        }
    }

    private static String goalProgressText(FrameSnapshot snap) {
        StageGoal goal = snap.goal();
        if (goal == null) {
            return "";
        }
        int total = coinTotalOf(snap);
        if (goal == StageGoal.STOMP_ENEMIES) {
            // 踩敌关也允许“收满本关全部金币”直接过关，所以同时显示金币进度
            return "踩敌 " + Math.min(snap.stomps(), snap.goalCount()) + "/" + snap.goalCount()
                    + " · 金币 " + snap.coinsCollected() + "/" + total;
        }
        if (total > snap.goalCount()) {
            return "金币 " + snap.coinsCollected() + "/" + total + " · 过关需 " + snap.goalCount();
        }
        return "金币 " + Math.min(snap.coinsCollected(), snap.goalCount()) + "/" + snap.goalCount();
    }

    private static int coinTotalOf(FrameSnapshot snap) {
        try {
            return LevelCatalog.stage(snap.stageNumber()).coinTotal();
        } catch (RuntimeException e) {
            return 0;
        }
    }

    /** 右上角爱心（9×8 逻辑像素点阵 ×2px = 18×16）：剩余生命为亮红色，已失去为暗灰。 */
    private static final int[][] HEART_SHAPE = {
            {0, 1, 1, 0, 0, 0, 1, 1, 0},
            {1, 1, 1, 1, 0, 1, 1, 1, 1},
            {1, 1, 1, 1, 1, 1, 1, 1, 1},
            {1, 1, 1, 1, 1, 1, 1, 1, 1},
            {0, 1, 1, 1, 1, 1, 1, 1, 0},
            {0, 0, 1, 1, 1, 1, 1, 0, 0},
            {0, 0, 0, 1, 1, 1, 0, 0, 0},
            {0, 0, 0, 0, 1, 0, 0, 0, 0}};
    private static final int HEART_RED = 0xE8384F;
    private static final int HEART_HI = 0xFF9AA5;
    private static final int HEART_LOST = 0x45566B;

    /**
     * 在右上角绘制生命爱心：从 {@code rightX} 向左排布 {@code maxLives} 颗，顶边 y={@code topY}。
     * 前 {@code lives} 颗为亮红色（左上带高光），其余为暗灰，一眼可辨剩余生命数。
     */
    public static void drawHearts(Graphics2D g, int rightX, int topY, int lives, int maxLives) {
        int total = Math.max(0, maxLives);
        if (total == 0) {
            return;
        }
        final int cell = 2;
        final int gap = 4;
        int cols = 9;
        int rows = HEART_SHAPE.length;
        int heartW = cols * cell;
        int x0 = rightX - total * heartW - (total - 1) * gap;
        for (int i = 0; i < total; i++) {
            int hx = x0 + i * (heartW + gap);
            boolean filled = i < lives;
            for (int r = 0; r < rows; r++) {
                for (int c = 0; c < cols; c++) {
                    if (HEART_SHAPE[r][c] == 0) {
                        continue;
                    }
                    int rgb;
                    if (!filled) {
                        rgb = HEART_LOST;
                    } else {
                        rgb = (r == 1 && (c == 1 || c == 2)) ? HEART_HI : HEART_RED;
                    }
                    g.setColor(new Color(rgb));
                    g.fillRect(hx + c * cell, topY + r * cell, cell, cell);
                }
            }
        }
    }

    private static void drawProgressBar(Graphics2D g, int x, int y, int w, int h, double ratio) {
        double r = Math.max(0, Math.min(1, ratio));
        g.setColor(new Color(0x24384F));
        g.fillRect(x, y, w, h);
        g.setColor(new Color(r < 0.25 ? 0xFF5A6E : 0x8FD05F));
        g.fillRect(x, y, (int) Math.round(w * r), h);
    }

    private static void rightText(Graphics2D g, String text, int rightX, int baseline) {
        FontMetrics fm = g.getFontMetrics();
        g.drawString(text, rightX - fm.stringWidth(text), baseline);
    }

    /** 1 位小数四舍五入。 */
    public static String oneDecimal(double value) {
        return String.format(Locale.ROOT, "%.1f", Math.round(value * 10.0) / 10.0);
    }

    /** 供界面层判断鼠标是否点在矩形内。 */
    public static boolean hit(Rectangle r, int mx, int my) {
        return r != null && r.contains(mx, my);
    }
}
