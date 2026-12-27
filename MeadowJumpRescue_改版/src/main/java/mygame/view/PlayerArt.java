package mygame.view;

import java.awt.AlphaComposite;
import java.awt.Color;
import java.awt.Composite;
import java.awt.Graphics2D;
import mygame.model.Player;

/**
 * 角色像素绘制（视图层）：18×24 逻辑像素点阵，2× 放大为 36×48 屏幕像素。
 *
 * <p>碰撞盒为 32×48，贴图高度与盒子对齐，含耳朵比碰撞盒左右各溢出 2px；
 * 四个姿态：待机、跑动 A、跑动 B、跳跃；朝左时整帧水平镜像。</p>
 *
 * <p>色板 15 色（改版需求说明书表 4-1 的角色部分），全部集中在本类常量中，
 * 作为默认皮肤"赤焰小兔"的原始配色；其它皮肤在 {@link Skins} 里按字符覆盖其中一部分，
 * 并可叠加一层 18×24 的配件点阵（帽子 / 围巾等），见 {@link Skin}。</p>
 */
public final class PlayerArt {

    // ===================== 角色 15 色色板（表 4-1） =====================
    public static final int C_HAIR = 0x2C2529;        // H 头发主色（轮廓）
    public static final int C_HAIR_HI = 0x4A4046;     // h 头发高光
    public static final int C_SKIN = 0xF4C6AC;        // S 皮肤主色
    public static final int C_SKIN_SHADE = 0xE7A597;  // d 皮肤暗部（耳内、下颌）
    public static final int C_BLUSH = 0xF0A69B;       // B 腮红
    public static final int C_DARK = 0x1A1517;        // K 眉毛、瞳孔、嘴线
    public static final int C_WHITE = 0xFBF7F2;       // W 眼高光、袜子白
    public static final int C_MOUTH = 0x8F3848;       // M 嘴内部
    public static final int C_SHIRT = 0xDC2F3E;       // R 上衣主色
    public static final int C_SHIRT_DARK = 0xA10B27;  // r 上衣暗部、袖肩
    public static final int C_SHORTS = 0xE8D28A;      // Y 短裤主色
    public static final int C_SHORTS_DARK = 0xCDB271; // y 短裤暗部
    public static final int C_SOCK = 0xF3EDE4;        // w 袜子、鞋面高光
    public static final int C_SHOE = 0xE8A04A;        // O 鞋主色
    public static final int C_SHOE_HI = 0xF5BE7A;     // o 鞋面高光

    /** 逻辑像素宽高。 */
    public static final int LOGICAL_W = 18;
    public static final int LOGICAL_H = 24;
    /** 放大倍数：2×。 */
    public static final int SCALE = 2;
    /** 屏幕贴图宽高：36×48。 */
    public static final int SPRITE_W = LOGICAL_W * SCALE;
    public static final int SPRITE_H = LOGICAL_H * SCALE;
    /** 贴图相对碰撞盒左侧的偏移（左溢 2px）。 */
    public static final int OFFSET_X = (SPRITE_W - 32) / 2;

    /** 待机帧。 */
    static final String[] IDLE = rows(
            ".....HHHHHHHH.....",
            "...HHHHhhHHHHHH...",
            "..HHSKKSSSSKKSHH..",
            "..HSKKKKSSKKKKSH..",
            "..HSSSSSSSSSSSSH..",
            "..SSSKWKSSKWKSSS..",
            "SdSSSKKKSSKKKSSSdS",
            "SdSSSKKKSSKKKSSSdS",
            "SdSBBSSSSSSSSBBSdS",
            "SSSBBSSSSSSSSBBSSS",
            "..SSSSSSMMSSSSSS..",
            "...SSSSSSSSSSSS...",
            "....RRRRRRRRRR....",
            "...rRRRRRRRRRRr...",
            "...rRRRRRRRRRRr...",
            "...SRRRRRRRRRRS...",
            "...SRRRRRRRRRRS...",
            "...SRRRRRRRRRRS...",
            "...S.YYYYYYYY.S...",
            "...S.YYYYYYYY.S...",
            "...S.YYY..YYY.S...",
            "......ww..ww......",
            ".....OoO..OoO.....",
            ".....OOO..OOO.....");

    /** 跑动 A：左腿抬起、右臂上收。 */
    static final String[] RUN_A = rows(
            ".....HHHHHHHH.....",
            "...HHHHhhHHHHHH...",
            "..HHSKKSSSSKKSHH..",
            "..HSKKKKSSKKKKSH..",
            "..HSSSSSSSSSSSSH..",
            "..SSSKWKSSKWKSSS..",
            "SdSSSKKKSSKKKSSSdS",
            "SdSSSKKKSSKKKSSSdS",
            "SdSBBSSSSSSSSBBSdS",
            "SSSBBSSSSSSSSBBSSS",
            "..SSSSSSMMSSSSSS..",
            "...SSSSSSSSSSSS...",
            "....RRRRRRRRRR....",
            "...rRRRRRRRRRRr...",
            "...rRRRRRRRRRRr...",
            "...SRRRRRRRRRRS...",
            "...SRRRRRRRRRRS...",
            "...SRRRRRRRRRRS...",
            "...S.YYYYYYYY.S...",
            "...S.YYYYYYYY.....",
            "...S.ww...YYY.....",
            "....OoO...ww......",
            "....OOO...OoO.....",
            "..........OOO.....");

    /** 跑动 B：跑动 A 的水平镜像。 */
    static final String[] RUN_B = rows(
            ".....HHHHHHHH.....",
            "...HHHHHHhhHHHH...",
            "..HHSKKSSSSKKSHH..",
            "..HSKKKKSSKKKKSH..",
            "..HSSSSSSSSSSSSH..",
            "..SSSKWKSSKWKSSS..",
            "SdSSSKKKSSKKKSSSdS",
            "SdSSSKKKSSKKKSSSdS",
            "SdSBBSSSSSSSSBBSdS",
            "SSSBBSSSSSSSSBBSSS",
            "..SSSSSSMMSSSSSS..",
            "...SSSSSSSSSSSS...",
            "....RRRRRRRRRR....",
            "...rRRRRRRRRRRr...",
            "...rRRRRRRRRRRr...",
            "...SRRRRRRRRRRS...",
            "...SRRRRRRRRRRS...",
            "...SRRRRRRRRRRS...",
            "...S.YYYYYYYY.S...",
            ".....YYYYYYYY.S...",
            ".....YYY...ww.S...",
            "......ww...OoO....",
            ".....OoO...OOO....",
            ".....OOO..........");

    /** 跳跃：双臂平举、双腿收起、嘴张大。 */
    static final String[] JUMP = rows(
            ".....HHHHHHHH.....",
            "...HHHHhhHHHHHH...",
            "..HHSKKSSSSKKSHH..",
            "..HSKKKKSSKKKKSH..",
            "..HSSSSSSSSSSSSH..",
            "..SSSKWKSSKWKSSS..",
            "SdSSSKKKSSKKKSSSdS",
            "SdSSSKKKSSKKKSSSdS",
            "SdSBBSSSSSSSSBBSdS",
            "SSSBBSSSSSSSSBBSSS",
            "..SSSSSSMMSSSSSS..",
            "...SSSSSMMSSSSS...",
            "....RRRRRRRRRR....",
            "SSSrRRRRRRRRRRrSSS",
            "SSSrRRRRRRRRRRrSSS",
            "....RRRRRRRRRR....",
            "....RRRRRRRRRR....",
            "....RRRRRRRRRR....",
            ".....YYYYYYYY.....",
            ".....YYYYYYYY.....",
            ".....ww...ww......",
            "....OoO....OoO....",
            "....OOO....OOO....",
            "..................");

    private static final String[][] POSES = {IDLE, RUN_A, RUN_B, JUMP};

    private PlayerArt() {
        throw new AssertionError("PlayerArt is a utility class");
    }

    private static String[] rows(String... rows) {
        if (rows.length != LOGICAL_H) {
            throw new IllegalStateException("player art must have " + LOGICAL_H + " rows");
        }
        for (String r : rows) {
            if (r.length() != LOGICAL_W) {
                throw new IllegalStateException("player art row length must be " + LOGICAL_W + ": " + r);
            }
        }
        return rows;
    }

    /** 取指定姿态的点阵。 */
    public static String[] poseRows(Player.Pose pose) {
        return POSES[Math.max(0, Math.min(POSES.length - 1, pose.ordinal()))];
    }

    /** 字符 → 颜色；'.' 或未知返回 0（透明）。 */
    public static int colorOf(char ch) {
        return switch (ch) {
            case 'H' -> C_HAIR;
            case 'h' -> C_HAIR_HI;
            case 'S' -> C_SKIN;
            case 'd' -> C_SKIN_SHADE;
            case 'B' -> C_BLUSH;
            case 'K' -> C_DARK;
            case 'W' -> C_WHITE;
            case 'M' -> C_MOUTH;
            case 'R' -> C_SHIRT;
            case 'r' -> C_SHIRT_DARK;
            case 'Y' -> C_SHORTS;
            case 'y' -> C_SHORTS_DARK;
            case 'w' -> C_SOCK;
            case 'O' -> C_SHOE;
            case 'o' -> C_SHOE_HI;
            default -> 0;
        };
    }

    /**
     * 绘制小兔（兼容旧签名，使用当前已装备皮肤）。坐标以碰撞盒左上角 (boxX, boxY) 为基准，
     * 贴图左移 2px 对齐 36px 宽，高度 48px 与碰撞盒一致。
     *
     * @param pose        姿态（IDLE / RUN_A / RUN_B / JUMP）
     * @param facingLeft  true 时整帧水平镜像
     * @param alpha       透明度（1.0 正常；无敌闪烁时传 0.35 等）
     */
    public static void draw(Graphics2D g, int boxX, int boxY, Player.Pose pose,
                            boolean facingLeft, float alpha) {
        draw(g, boxX, boxY, pose, facingLeft, alpha, Skins.current(), 0L);
    }

    /**
     * 绘制小兔（可指定皮肤）。几何规则与旧版完全一致，皮肤只影响
     * "每个格子用哪个颜色、哪些格子被配件层盖住"，不改变贴图尺寸与位置。
     */
    public static void draw(Graphics2D g, int boxX, int boxY, Player.Pose pose,
                            boolean facingLeft, float alpha, Skin skin) {
        draw(g, boxX, boxY, pose, facingLeft, alpha, skin, 0L);
    }

    /**
     * 绘制小兔（可指定皮肤 + 动画时刻）。
     *
     * @param tick 动画时刻（帧号 / 毫秒刻度均可）：驱动配件交替帧（围巾飘动）
     *             与 {@link Skin#GLINT} 闪光像素的亮暗切换
     */
    public static void draw(Graphics2D g, int boxX, int boxY, Player.Pose pose,
                            boolean facingLeft, float alpha, Skin skin, long tick) {
        String[] art = poseRows(pose);
        Skin s = skin == null ? Skins.DEFAULT : skin;
        boolean alt = altFrame(s, tick);
        boolean glint = glintBright(tick);
        Composite old = g.getComposite();
        if (alpha < 0.999f) {
            g.setComposite(AlphaComposite.getInstance(AlphaComposite.SRC_OVER, Math.max(0f, alpha)));
        }
        int baseX = boxX - OFFSET_X;
        for (int r = 0; r < LOGICAL_H; r++) {
            int y = boxY + r * SCALE;
            for (int c = 0; c < LOGICAL_W; c++) {
                int rgb = cellRgb(s, art, r, c, alt, glint);
                if (rgb == 0) {
                    continue;
                }
                int col = facingLeft ? (LOGICAL_W - 1 - c) : c;
                g.setColor(new Color(rgb));
                g.fillRect(baseX + col * SCALE, y, SCALE, SCALE);
            }
        }
        g.setComposite(old);
    }

    /**
     * 大号预览（换肤页卡片用）：把 18×24 点阵按 {@code scale} 倍放大、朝右绘制，
     * 水平以 {@code centerX} 居中，顶边从 {@code topY} 开始。
     */
    public static void drawLarge(Graphics2D g, int centerX, int topY, Player.Pose pose, int scale, Skin skin) {
        drawLarge(g, centerX, topY, pose, scale, skin, 0L);
    }

    /** 大号预览（带动画时刻，驱动配件交替帧与闪光像素）。 */
    public static void drawLarge(Graphics2D g, int centerX, int topY, Player.Pose pose, int scale,
                                 Skin skin, long tick) {
        String[] art = poseRows(pose);
        Skin s = skin == null ? Skins.DEFAULT : skin;
        int sc = Math.max(1, scale);
        boolean alt = altFrame(s, tick);
        boolean glint = glintBright(tick);
        int baseX = centerX - (LOGICAL_W * sc) / 2;
        for (int r = 0; r < LOGICAL_H; r++) {
            int y = topY + r * sc;
            for (int c = 0; c < LOGICAL_W; c++) {
                int rgb = cellRgb(s, art, r, c, alt, glint);
                if (rgb == 0) {
                    continue;
                }
                g.setColor(new Color(rgb));
                g.fillRect(baseX + c * sc, y, sc, sc);
            }
        }
    }

    /**
     * 纯色剪影（特效层残影用）：按与 {@link #draw} 完全相同的格子形状、
     * 连配件层一起用单一颜色 + 指定透明度填充，不参与碰撞与逻辑。
     */
    public static void drawSilhouette(Graphics2D g, int boxX, int boxY, Player.Pose pose,
                                      boolean facingLeft, float alpha, int rgb, Skin skin, long tick) {
        String[] art = poseRows(pose);
        Skin s = skin == null ? Skins.DEFAULT : skin;
        boolean alt = altFrame(s, tick);
        boolean glint = glintBright(tick);
        Composite old = g.getComposite();
        g.setComposite(AlphaComposite.getInstance(AlphaComposite.SRC_OVER, Math.max(0f, Math.min(1f, alpha))));
        g.setColor(new Color(rgb));
        int baseX = boxX - OFFSET_X;
        for (int r = 0; r < LOGICAL_H; r++) {
            int y = boxY + r * SCALE;
            for (int c = 0; c < LOGICAL_W; c++) {
                if (cellRgb(s, art, r, c, alt, glint) == 0) {
                    continue;
                }
                int col = facingLeft ? (LOGICAL_W - 1 - c) : c;
                g.fillRect(baseX + col * SCALE, y, SCALE, SCALE);
            }
        }
        g.setComposite(old);
    }

    /** 配件交替帧：每 8 个 tick 切换一次；仅当皮肤定义了交替配件层（如飘动的围巾）时才生效。 */
    private static boolean altFrame(Skin s, long tick) {
        return s.hasAltOverlay() && ((tick / 8) & 1L) == 1L;
    }

    /** 闪光像素亮暗：每 12 个 tick 交替一次。 */
    private static boolean glintBright(long tick) {
        return ((tick / 12) & 1L) == 0L;
    }

    /** 单元格最终颜色：配件层覆盖底图字符 → 闪光像素取亮暗色 → 皮肤色板覆盖 → 原始 15 色色板。 */
    private static int cellRgb(Skin s, String[] art, int r, int c, boolean alt, boolean glint) {
        char ch = art[r].charAt(c);
        String ov = s.overlayRow(r, alt);
        if (ov != null) {
            char oc = ov.charAt(c);
            if (oc != '.') {
                ch = oc;
            }
        }
        if (ch == '.') {
            return 0;
        }
        if (ch == Skin.GLINT) {
            return glint ? s.glintBright() : s.glintDim();
        }
        return s.colorOf(ch);
    }
}
