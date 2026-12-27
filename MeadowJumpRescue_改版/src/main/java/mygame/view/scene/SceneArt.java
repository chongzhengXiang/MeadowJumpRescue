package mygame.view.scene;

import java.awt.AlphaComposite;
import java.awt.Color;
import java.awt.Composite;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.geom.Path2D;
import java.awt.image.BufferedImage;
import java.util.Map;
import java.util.Random;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Consumer;

/**
 * 场景像素画笔（视图层，纯代码绘制，不引入图片素材）。
 *
 * <p>全部图形按 2px 逻辑像素绘制：天空阶梯渐变、星月/行星、云、远中近景山脉剪影、
 * 主题地标（风车、小屋、浮空岛、遗迹拱门、雪山、宝塔、灯笼串、霓虹天际线、火山……）、
 * 天气粒子（萤火/雪花/花瓣/余烬）以及主题化的地面与平台。静态层由各 {@link SceneTheme}
 * 在构建时调用本类方法离屏预渲染；动态层（粒子）每帧调用，使用缓存的光晕贴图避免反复分配。</p>
 */
public final class SceneArt {

    public static final int W = 800;
    public static final int H = 600;
    public static final int GROUND = 540;

    /** 地面表层装饰样式（决定草皮上的小花 / 发光蘑菇 / 熔岩余烬 / 霓虹灯带等）。 */
    public enum GroundDecor {
        /** 暖色小花（草原、暮色、庭院）。 */
        FLOWERS,
        /** 无装饰（荒原）。 */
        NONE,
        /** 积雪（不画花）。 */
        SNOW,
        /** 熔岩余烬：橙红发光小点。 */
        EMBERS,
        /** 荧光蘑菇：青绿发光小伞。 */
        MUSHROOMS,
        /** 霓虹灯条：青/粉发光短线。 */
        NEON
    }

    private SceneArt() {
        throw new AssertionError("SceneArt is a utility class");
    }

    /** 动画时间：按 60 帧/秒把帧号换为秒（暂停/结算时帧号停住，动效也随之静止）。 */
    public static double time(long frame) {
        return frame / 60.0;
    }

    // ===================== 基础工具 =====================

    public static Color c(int hex) {
        return new Color(hex);
    }

    public static Color c(int hex, int a) {
        return new Color((hex >> 16) & 255, (hex >> 8) & 255, hex & 255, Math.max(0, Math.min(255, a)));
    }

    public static Color mix(Color a, Color b, double t) {
        double k = Math.max(0, Math.min(1, t));
        return new Color((int) Math.round(a.getRed() + (b.getRed() - a.getRed()) * k),
                (int) Math.round(a.getGreen() + (b.getGreen() - a.getGreen()) * k),
                (int) Math.round(a.getBlue() + (b.getBlue() - a.getBlue()) * k));
    }

    public static int mixHex(int a, int b, double t) {
        Color m = mix(c(a), c(b), t);
        return (m.getRed() << 16) | (m.getGreen() << 8) | m.getBlue();
    }

    public static void rect(Graphics2D g, int x, int y, int w, int h, int hex) {
        g.setColor(c(hex));
        g.fillRect(x, y, w, h);
    }

    public static void rectA(Graphics2D g, int x, int y, int w, int h, int hex, int a) {
        g.setColor(c(hex, a));
        g.fillRect(x, y, w, h);
    }

    private static Color sample(int[] hex, double[] pos, double t) {
        if (t <= pos[0]) {
            return c(hex[0]);
        }
        for (int i = 1; i < pos.length; i++) {
            if (t <= pos[i]) {
                double k = (t - pos[i - 1]) / (pos[i] - pos[i - 1]);
                return mix(c(hex[i - 1]), c(hex[i]), k);
            }
        }
        return c(hex[hex.length - 1]);
    }

    /** 4px 一档的阶梯渐变天空 + 稀疏抖动过渡，铺到 {@code bottom} 为止。 */
    public static void sky(Graphics2D g, int[] hex, double[] pos, int bottom) {
        int band = 4;
        Random rnd = new Random(11);
        for (int y = 0; y < bottom; y += band) {
            double t = (y + band / 2.0) / bottom;
            g.setColor(sample(hex, pos, t));
            g.fillRect(0, y, W, band);
            Color up = sample(hex, pos, Math.max(0, t - 0.02));
            Color dn = sample(hex, pos, Math.min(1, t + 0.02));
            for (int x = 0; x < W; x += 2) {
                double r = rnd.nextDouble();
                if (r < 0.045) {
                    g.setColor(up);
                    g.fillRect(x, y, 2, 2);
                } else if (r < 0.09) {
                    g.setColor(dn);
                    g.fillRect(x, y + 2, 2, 2);
                }
            }
        }
    }

    // ===================== 光晕（静态直接绘制 / 动态用缓存贴图） =====================

    private static BufferedImage buildGlow(int rx, int ry, int hex, int block, double alpha) {
        int lw = Math.max(2, (rx * 2) / block);
        int lh = Math.max(2, (ry * 2) / block);
        BufferedImage im = new BufferedImage(lw, lh, BufferedImage.TYPE_INT_ARGB);
        for (int y = 0; y < lh; y++) {
            for (int x = 0; x < lw; x++) {
                double dx = (x + 0.5) / lw * 2 - 1;
                double dy = (y + 0.5) / lh * 2 - 1;
                double d = Math.sqrt(dx * dx + dy * dy);
                if (d >= 1) {
                    continue;
                }
                double a = alpha * Math.pow(1 - d, 2.2);
                int alphaByte = Math.max(0, Math.min(255, (int) Math.round(a * 255)));
                im.setRGB(x, y, (alphaByte << 24) | (hex & 0xFFFFFF));
            }
        }
        return im;
    }

    /** 径向柔光（低分辨率 + 最近邻放大成 2/4px 像素块）；用于静态背景构建。 */
    public static void radialGlow(Graphics2D g, int cx, int cy, int rx, int ry, int hex, double alpha, int block) {
        BufferedImage im = buildGlow(rx, ry, hex, block, alpha);
        g.drawImage(im, cx - rx, cy - ry, im.getWidth() * block, im.getHeight() * block, null);
    }

    private static final Map<Long, BufferedImage> GLOW_CACHE = new ConcurrentHashMap<>();

    private static BufferedImage glowSprite(int rx, int ry, int hex) {
        long key = ((long) rx << 40) | ((long) ry << 20) | (hex & 0xFFFFFFL);
        return GLOW_CACHE.computeIfAbsent(key, k -> buildGlow(rx, ry, hex, 2, 1.0));
    }

    /** 每帧使用的柔光：贴图缓存 + 透明度叠加，不分配临时图片。 */
    public static void drawGlow(Graphics2D g, int cx, int cy, int rx, int ry, int hex, double alpha) {
        float a = (float) Math.max(0, Math.min(1, alpha));
        if (a <= 0.004f) {
            return;
        }
        BufferedImage sp = glowSprite(rx, ry, hex);
        Composite old = g.getComposite();
        g.setComposite(AlphaComposite.getInstance(AlphaComposite.SRC_OVER, a));
        g.drawImage(sp, cx - rx, cy - ry, sp.getWidth() * 2, sp.getHeight() * 2, null);
        g.setComposite(old);
    }

    // ===================== 天空元素 =====================

    public static void stars(Graphics2D g, long seed, int count, int maxY, int[] palette,
                             int avoidX, int avoidY, int avoidR) {
        Random rnd = new Random(seed);
        for (int i = 0; i < count; i++) {
            int x = rnd.nextInt(W / 2) * 2;
            int y = (int) (maxY * Math.pow(rnd.nextDouble(), 1.22)) / 2 * 2;
            if (avoidR > 0 && Math.abs(x - avoidX) < avoidR && Math.abs(y - avoidY) < avoidR) {
                continue;
            }
            int hex = palette[rnd.nextInt(palette.length)];
            rect(g, x, y, 2, 2, hex);
            if (rnd.nextDouble() < 0.10) {
                rectA(g, x - 2, y, 2, 2, hex, 110);
                rectA(g, x + 2, y, 2, 2, hex, 110);
                rectA(g, x, y - 2, 2, 2, hex, 110);
                rectA(g, x, y + 2, 2, 2, hex, 110);
            }
        }
    }

    /** 十字星：中心 2×2 亮核，四向递减光芒。 */
    public static void sparkle(Graphics2D g, int x, int y, int len, int hex) {
        rect(g, x, y, 2, 2, 0xFFFFFF);
        for (int i = 1; i <= len; i++) {
            int a = 200 - (i - 1) * 46;
            rectA(g, x, y - i * 2, 2, 2, hex, a);
            rectA(g, x, y + i * 2, 2, 2, hex, a);
            rectA(g, x - i * 2, y, 2, 2, hex, a);
            rectA(g, x + i * 2, y, 2, 2, hex, a);
        }
    }

    public static void milkyWay(Graphics2D g, long seed, int x0, int y0, int x1, int y1, int spread, int hex, int count) {
        Random rnd = new Random(seed);
        int steps = 7;
        for (int i = 0; i < steps; i++) {
            double k = (i + 0.5) / steps;
            int cx = (int) (x0 + (x1 - x0) * k);
            int cy = (int) (y0 + (y1 - y0) * k);
            radialGlow(g, cx, cy, spread * 2, spread * 3 / 2, hex, 0.075, 4);
        }
        double nx = -(y1 - y0), ny = (x1 - x0);
        double nl = Math.max(1e-6, Math.hypot(nx, ny));
        for (int i = 0; i < count; i++) {
            double k = rnd.nextDouble();
            double gs = (rnd.nextGaussian()) * spread * 0.45;
            int x = (int) ((x0 + (x1 - x0) * k + nx / nl * gs) / 2) * 2;
            int y = (int) ((y0 + (y1 - y0) * k + ny / nl * gs) / 2) * 2;
            if (x < 0 || x >= W || y < 0 || y >= H) {
                continue;
            }
            int a = 28 + rnd.nextInt(90);
            rectA(g, x, y, 2, 2, hex, a);
        }
    }

    /** 像素月亮：月晕 + 圆盘 + 月海斑 + 左上受光。 */
    public static void moon(Graphics2D g, int cx, int cy, int r, int body, int shade, int rim, int halo) {
        radialGlow(g, cx, cy, r * 5, r * 5, halo, 0.20, 4);
        radialGlow(g, cx, cy, r * 3, r * 3, halo, 0.18, 4);
        int[][] craters = {{-11, -7, 5}, {3, -13, 3}, {-3, 5, 7}, {12, 4, 4}, {-15, 8, 3}, {5, 14, 3}, {14, -8, 2}};
        for (int dy = -r; dy < r; dy += 2) {
            for (int dx = -r; dx < r; dx += 2) {
                int px = dx + 1, py = dy + 1;
                if (px * px + py * py > r * r) {
                    continue;
                }
                boolean dark = px + py > r * 0.62;
                int col = dark ? shade : body;
                for (int[] cr : craters) {
                    int ccx = cr[0] * r / 36, ccy = cr[1] * r / 36, rr = Math.max(2, cr[2] * r / 36);
                    int ddx = px - ccx, ddy = py - ccy;
                    if (ddx * ddx + ddy * ddy <= rr * rr) {
                        col = mixHex(col, dark ? rim : shade, 0.55);
                    }
                }
                if (px * px + py * py > (r - 2) * (r - 2) && px + py < 0) {
                    col = rim;
                }
                rect(g, cx + dx, cy + dy, 2, 2, col);
            }
        }
    }

    /** 像素落日：无月海的圆盘，下半渐暗、上半靠外缘打亮边，外加暖色光晕。 */
    public static void sun(Graphics2D g, int cx, int cy, int r, int body, int low, int rim, int halo) {
        radialGlow(g, cx, cy, r * 3, r * 3, halo, 0.24, 4);
        radialGlow(g, cx, cy, r * 2, r * 2, halo, 0.20, 4);
        for (int dy = -r; dy < r; dy += 2) {
            for (int dx = -r; dx < r; dx += 2) {
                int px = dx + 1, py = dy + 1;
                if (px * px + py * py > r * r) {
                    continue;
                }
                double k = (py + r) / (2.0 * r);              // 0 顶 → 1 底
                int col = mixHex(body, low, k * 0.9);
                if (px * px + py * py > (r - 3) * (r - 3) && py < 0) {
                    col = mixHex(col, rim, 0.65);
                }
                // 横向光带（落日常见的分层条纹）
                if (dy > r * 0.15 && ((dy / 6) % 3 == 0)) {
                    col = mixHex(col, low, 0.45);
                }
                rect(g, cx + dx, cy + dy, 2, 2, col);
            }
        }
    }

    /** 像素云：椭圆并集 + 顶缘描边 + 上下渐变。 */
    public static BufferedImage cloud(int w, int h, long seed, int topHex, int bodyHex, int lowHex, int rimHex) {
        int gw = w / 2, gh = h / 2;
        boolean[][] in = new boolean[gw][gh];
        fillEllipse(in, w * 0.50, h * 0.84, w * 0.44, h * 0.15);
        Random rnd = new Random(seed);
        int bumps = 5 + rnd.nextInt(3);
        for (int i = 0; i < bumps; i++) {
            double u = (i + 0.5) / bumps;
            double bx = w * (0.12 + 0.76 * u) + (rnd.nextDouble() - 0.5) * w * 0.04;
            double by = h * (0.52 + rnd.nextDouble() * 0.14);
            double arch = Math.sin(u * Math.PI);
            double rx = w * (0.085 + rnd.nextDouble() * 0.045);
            double ry = h * (0.16 + arch * 0.24 + rnd.nextDouble() * 0.10);
            fillEllipse(in, bx, by, rx, ry);
            if (arch > 0.3) {
                fillEllipse(in, bx + (rnd.nextDouble() - 0.5) * w * 0.10, by - ry * 0.55,
                        rx * 0.62, ry * 0.55);
            }
        }
        BufferedImage im = new BufferedImage(w, h, BufferedImage.TYPE_INT_ARGB);
        for (int gy = 0; gy < gh; gy++) {
            for (int gx = 0; gx < gw; gx++) {
                if (!in[gx][gy]) {
                    continue;
                }
                boolean top = gy == 0 || !in[gx][gy - 1];
                boolean bottom = gy == gh - 1 || !in[gx][gy + 1];
                int col;
                if (top) {
                    col = rimHex;
                } else if (bottom) {
                    col = lowHex;
                } else {
                    double k = gy / (double) gh;
                    col = mixHex(topHex, bodyHex, Math.min(1, k * 1.15));
                }
                for (int dy = 0; dy < 2; dy++) {
                    for (int dx = 0; dx < 2; dx++) {
                        im.setRGB(gx * 2 + dx, gy * 2 + dy, 0xFF000000 | col);
                    }
                }
            }
        }
        return im;
    }

    private static void fillEllipse(boolean[][] in, double cx, double cy, double rx, double ry) {
        int gw = in.length, gh = in[0].length;
        for (int gy = 0; gy < gh; gy++) {
            for (int gx = 0; gx < gw; gx++) {
                double dx = (gx * 2 + 1 - cx) / rx;
                double dy = (gy * 2 + 1 - cy) / ry;
                if (dx * dx + dy * dy <= 1) {
                    in[gx][gy] = true;
                }
            }
        }
    }

    // ===================== 山脊 / 植被 =====================

    /**
     * 一层山脊剪影：正弦叠加（或尖锐峰）按 2px 列量化成像素台阶。
     * {@code snowFrom < 1.0} 时在高处叠加积雪受光面。
     */
    public static void mountains(Graphics2D g, int baseY, double amp, long seed, int bodyHex, int rimHex,
                                 int snowHex, int snowShadeHex, boolean sharp, double snowFrom) {
        Random rnd = new Random(seed);
        double f1 = 0.0032 + rnd.nextDouble() * 0.0016;
        double f2 = 0.0085 + rnd.nextDouble() * 0.0035;
        double f3 = 0.0200 + rnd.nextDouble() * 0.0070;
        double f4 = 0.0470 + rnd.nextDouble() * 0.0150;
        double p1 = rnd.nextDouble() * Math.PI * 2, p2 = rnd.nextDouble() * Math.PI * 2;
        double p3 = rnd.nextDouble() * Math.PI * 2, p4 = rnd.nextDouble() * Math.PI * 2;
        int cols = W / 2 + 2;
        double[] hv = new double[cols];
        int[] tops = new int[cols];
        for (int i = 0; i < cols; i++) {
            double x = i * 2.0;
            double v = 0.46 * Math.sin(x * f1 + p1) + 0.30 * Math.sin(x * f2 + p2)
                    + 0.18 * Math.sin(x * f3 + p3) + 0.08 * Math.sin(x * f4 + p4);
            if (sharp) {
                double peak = Math.pow(Math.abs(Math.sin(x * f2 * 0.58 + p1 * 0.7 + p2 * 0.4)), 0.58);
                double detail = Math.pow(Math.abs(Math.sin(x * f3 * 0.9 + p3)), 0.7);
                v = 0.42 * v + 0.66 * peak + 0.16 * detail - 0.22;
            }
            hv[i] = v;
            tops[i] = (int) Math.round((baseY - v * amp) / 2.0) * 2;
        }
        for (int i = 0; i < cols; i++) {
            int x = i * 2;
            if (x >= W) {
                break;
            }
            int top = Math.min(tops[i], H);
            rect(g, x, top, 2, H - top, bodyHex);
            rect(g, x, top, 2, 2, rimHex);
            rect(g, x, top + 2, 2, 2, mixHex(bodyHex, rimHex, 0.30));
            if (i % 3 == 0) {
                rectA(g, x, top + 8 + (i * 7) % 22, 2, 4 + (i * 5) % 8, mixHex(bodyHex, 0x000000, 0.18), 70);
            }
        }
        if (snowFrom < 1.0) {
            for (int i = 0; i < cols - 1; i++) {
                int x = i * 2;
                if (x >= W) {
                    break;
                }
                double rel = hv[i];
                if (rel < snowFrom) {
                    continue;
                }
                double dh = hv[i + 1] - hv[i];
                boolean lit = dh <= 0;
                int cap = (int) ((rel - snowFrom) * amp * 0.95);
                cap += ((i * 7) % 5) * 2 - 4;
                cap = Math.max(0, Math.min(46, cap));
                if (cap < 4) {
                    continue;
                }
                int top = tops[i];
                int sc = lit ? snowHex : snowShadeHex;
                rect(g, x, top + 2, 2, cap, sc);
                rect(g, x, top + 2, 2, 2, lit ? 0xFFFFFF : rimHex);
                if ((i * 13) % 7 == 0) {
                    rect(g, x, top + 6 + cap / 2, 2, 4, mixHex(bodyHex, snowShadeHex, 0.35));
                }
            }
        }
    }

    /** 松树剪影：三层树冠；{@code snowHex != 0} 时积雪压顶。 */
    public static void pine(Graphics2D g, int cx, int baseY, int h, int bodyHex, int rimHex, int snowHex) {
        rect(g, cx - 2, baseY - 6, 4, 6, mixHex(bodyHex, 0x000000, 0.25));
        for (int t = 0; t < 3; t++) {
            int tierBase = baseY - 4 - t * h * 22 / 100;
            int tierH = h * 48 / 100;
            int halfMax = Math.max(4, h * 30 / 100 - t * h * 4 / 100);
            for (int y = tierBase - tierH; y < tierBase; y += 2) {
                double k = (y - (tierBase - tierH)) / (double) tierH;
                int half = (int) Math.max(2, Math.round(halfMax * (0.28 + 0.72 * k))) / 2 * 2;
                rect(g, cx - half, y, half * 2, 2, bodyHex);
                rectA(g, cx - half, y, 2, 2, rimHex, 150);
                if (snowHex != 0 && k < 0.34) {
                    rect(g, cx - half, y, Math.min(half * 2, 6 + (t == 2 ? 2 : 0)), 2, snowHex);
                }
            }
        }
        rect(g, cx - 2, baseY - h - 6, 4, 2, snowHex != 0 ? snowHex : bodyHex);
    }

    /** 阔叶树剪影：树干 + 团状树冠 + 左上受光叶簇。 */
    public static void tree(Graphics2D g, int cx, int baseY, int h, int bodyHex, int rimHex, int lightHex) {
        rect(g, cx - 3, baseY - h * 45 / 100, 6, h * 45 / 100, bodyHex);
        rect(g, cx - 7, baseY - h * 30 / 100, 4, 4, bodyHex);
        rect(g, cx + 3, baseY - h * 36 / 100, 4, 4, bodyHex);
        Random rnd = new Random(cx * 31L + h);
        int blobs = 9;
        for (int i = 0; i < blobs; i++) {
            double a = rnd.nextDouble() * Math.PI * 2;
            double rr = rnd.nextDouble() * h * 0.22;
            int bx = (int) (cx + Math.cos(a) * rr);
            int by = (int) (baseY - h * 62 / 100 + Math.sin(a) * rr * 0.7);
            int rw = 12 + rnd.nextInt(16);
            for (int yy = -rw; yy <= rw; yy += 2) {
                int half = (int) Math.sqrt(Math.max(0, rw * rw - yy * yy * 1.8)) / 2 * 2;
                rect(g, bx - half, by + yy, half * 2, 2, bodyHex);
            }
        }
        int[][] specks = {{-18, -8}, {-10, -18}, {2, -24}, {-24, 2}, {10, -12}, {-4, -6}};
        for (int[] s : specks) {
            rectA(g, cx + s[0] * h / 90, baseY - h * 62 / 100 + s[1] * h / 90, 4, 2, rimHex, 170);
            rectA(g, cx + s[0] * h / 90 + 2, baseY - h * 62 / 100 + s[1] * h / 90 + 2, 2, 2, lightHex, 140);
        }
    }

    /** 枯树 / 荆棘树剪影：弯曲主干 + 多级折枝，无叶，靠边缘受光勾出轮廓。 */
    public static void deadTree(Graphics2D g, int cx, int baseY, int h, int bodyHex, int rimHex, long seed) {
        Random rnd = new Random(seed);
        // 主干：自下而上略有弯折，越往上越细
        int steps = h * 56 / 100 / 2;
        double lean = (rnd.nextDouble() - 0.5) * 0.24;
        int tx = cx, ty = baseY;
        for (int i = 0; i < steps; i++) {
            double k = i / (double) Math.max(1, steps - 1);
            int half = (int) Math.max(2, Math.round((7 - k * 5) / 2.0) * 2);
            int yy = baseY - i * 2;
            int xx = (int) Math.round(cx + Math.sin(k * 2.4 + seed % 7) * h * 0.05 + (k * k) * lean * h * 2) / 2 * 2;
            rect(g, xx - half, yy - 2, half * 2, 2, bodyHex);
            rectA(g, xx - half, yy - 2, 2, 2, rimHex, 150);
            tx = xx;
            ty = yy;
        }
        // 折枝：从主干不同高度向两侧斜上伸展，再分小叉
        int branches = 4 + rnd.nextInt(2);
        for (int b = 0; b < branches; b++) {
            double k = 0.34 + 0.12 * b + rnd.nextDouble() * 0.04;
            int sx = (int) Math.round(cx + (k * k) * lean * h * 2) / 2 * 2;
            int sy = (int) (baseY - h * 0.56 * k);
            int side = (b % 2 == 0) ? 1 : -1;
            double ang = Math.toRadians(side > 0 ? -38 - rnd.nextInt(18) : -142 + rnd.nextInt(18));
            int len = (int) (h * (0.26 + rnd.nextDouble() * 0.16));
            int px = sx, py = sy;
            for (int i = 0; i < len; i += 2) {
                double kk = i / (double) len;
                ang += side * 0.028;                       // 枝梢略微上扬
                px = (int) Math.round(px + Math.cos(ang) * 2);
                py = (int) Math.round(py + Math.sin(ang) * 2);
                int th = kk < 0.55 ? 4 : 2;
                rect(g, px, py, th, 2, bodyHex);
                if (i % 8 == 0 && kk < 0.7) {
                    rectA(g, px, py, 2, 2, rimHex, 170);
                }
                // 小叉
                if (i > len * 0.4 && i % 10 < 2) {
                    int dir = rnd.nextBoolean() ? 1 : -1;
                    for (int t = 0; t < 4 + rnd.nextInt(4); t++) {
                        rect(g, px + dir * t * 2, py - t * 2, 2, 2, bodyHex);
                    }
                }
            }
            rect(g, px, py, 2, 2, rimHex);
        }
        // 树根分叉
        rect(g, cx - 9, baseY - 4, 6, 4, bodyHex);
        rect(g, cx + 3, baseY - 4, 6, 4, bodyHex);
        if (tx != cx || ty != baseY) {
            rect(g, tx - 2, ty - 4, 4, 2, rimHex);
        }
    }

    // ===================== 中景地标 =====================

    /** 风车剪影（塔身 + 四片宽桨叶，带暖光小窗）。 */
    public static void windmill(Graphics2D g, int cx, int baseY, int h, int bodyHex, int rimHex, int warmHex) {
        int topW = 12, botW = 26;
        int topY = baseY - h * 58 / 100;
        for (int y = topY; y < baseY; y += 2) {
            double k = (y - topY) / (double) (baseY - topY);
            int half = (int) Math.round((topW + (botW - topW) * k)) / 2 * 2;
            rect(g, cx - half, y, half * 2, 2, bodyHex);
            rectA(g, cx - half, y, 2, 2, rimHex, 200);
            if (y % 8 == 0) {
                rectA(g, cx - half, y, half * 2, 2, mixHex(bodyHex, 0x000000, 0.35), 90);
            }
        }
        for (int i = 0; i < 12; i += 2) {
            int half = 10 - i;
            if (half <= 0) {
                continue;
            }
            rect(g, cx - half, topY - 12 + i, half * 2, 2, bodyHex);
            rectA(g, cx - half, topY - 12 + i, 2, 2, rimHex, 210);
        }
        int wy = topY + 26;
        rect(g, cx - 3, wy, 6, 8, warmHex);
        rect(g, cx - 1, wy, 2, 8, mixHex(warmHex, bodyHex, 0.5));
        radialGlow(g, cx, wy + 4, 16, 16, warmHex, 0.40, 2);
        rect(g, cx - 3, baseY - 26, 6, 10, mixHex(warmHex, 0x000000, 0.55));
        radialGlow(g, cx, baseY - 21, 12, 12, warmHex, 0.22, 2);
        int hubX = cx, hubY = topY - 4;
        int len = h * 48 / 100;
        for (int k = 0; k < 4; k++) {
            double ang = Math.toRadians(k * 90 + 26);
            double cos = Math.cos(ang), sin = Math.sin(ang);
            double nx = -sin, ny = cos;
            for (int r = 6; r <= len; r += 2) {
                int x = (int) (hubX + cos * r) / 2 * 2;
                int y = (int) (hubY + sin * r) / 2 * 2;
                rect(g, x, y, 2, 2, bodyHex);
                if (r > len * 0.32) {
                    int width = r > len * 0.55 ? 5 : 3;
                    for (int w = -width; w <= width; w += 2) {
                        int px = (int) (hubX + cos * r + nx * w) / 2 * 2;
                        int py = (int) (hubY + sin * r + ny * w) / 2 * 2;
                        rectA(g, px, py, 2, 2, bodyHex, 255);
                    }
                    if ((r / 2) % 4 == 0) {
                        int px = (int) (hubX + cos * r - nx * 4) / 2 * 2;
                        int py = (int) (hubY + sin * r - ny * 4) / 2 * 2;
                        rectA(g, px, py, 2, 2, rimHex, 170);
                    }
                }
            }
        }
        rect(g, hubX - 4, hubY - 4, 8, 8, bodyHex);
        rect(g, hubX - 4, hubY - 4, 8, 2, rimHex);
        rect(g, hubX - 2, hubY - 2, 4, 4, warmHex);
    }

    /** 小屋剪影：斜顶 + 烟囱 + 暖窗 + 窗光光晕。 */
    public static void cabin(Graphics2D g, int cx, int baseY, int w, int h, int bodyHex, int rimHex, int warmHex) {
        int x0 = cx - w / 2;
        rect(g, x0, baseY - h, w, h, bodyHex);
        rect(g, x0, baseY - h, 2, h, rimHex);
        for (int i = 0; i < 12; i += 2) {
            int half = w / 2 + 6 - i * 2;
            rect(g, x0 - 6 + i * 2, baseY - h - 12 + i, half * 2 - 4, 2, bodyHex);
            rectA(g, x0 - 6 + i * 2, baseY - h - 12 + i, 2, 2, rimHex, 170);
        }
        rect(g, x0 + w - 16, baseY - h - 18, 6, 12, bodyHex);
        rect(g, x0 + w - 16, baseY - h - 18, 2, 12, rimHex);
        int wx = x0 + w / 2 - 4, wy = baseY - h + 8;
        rect(g, wx, wy, 8, 10, warmHex);
        rect(g, wx + 3, wy, 2, 10, mixHex(warmHex, bodyHex, 0.55));
        rect(g, wx, wy + 4, 8, 2, mixHex(warmHex, bodyHex, 0.55));
        radialGlow(g, wx + 4, wy + 5, 26, 26, warmHex, 0.30, 2);
        rect(g, cx + 2, baseY - 12, 5, 12, mixHex(bodyHex, 0x000000, 0.25));
    }

    /** 水晶簇：几根尖晶 + 受光棱线 + 尖端辉光。 */
    public static void crystals(Graphics2D g, int cx, int baseY, int scale, long seed,
                                int bodyHex, int hiHex, int glowHex) {
        Random rnd = new Random(seed);
        int n = 4 + rnd.nextInt(3);
        for (int i = 0; i < n; i++) {
            int off = (i - n / 2) * 10 * scale + rnd.nextInt(6) - 3;
            int w = (5 + rnd.nextInt(5)) * scale;
            int h = (18 + rnd.nextInt(26)) * scale;
            int bx = cx + off;
            Path2D.Double p = new Path2D.Double();
            p.moveTo(bx - w, baseY);
            p.lineTo(bx - w + 1, baseY - h * 0.62);
            p.lineTo(bx - 1, baseY - h);
            p.lineTo(bx + 2, baseY - h + 4);
            p.lineTo(bx + w - 1, baseY - h * 0.55);
            p.lineTo(bx + w, baseY);
            p.closePath();
            g.setColor(c(bodyHex));
            g.fill(p);
            g.setColor(c(hiHex));
            Path2D.Double hi = new Path2D.Double();
            hi.moveTo(bx - w + 1, baseY);
            hi.lineTo(bx - w + 2, baseY - h * 0.62);
            hi.lineTo(bx - 1, baseY - h + 2);
            hi.lineTo(bx - 1, baseY);
            hi.closePath();
            g.fill(hi);
            radialGlow(g, bx, baseY - h, 14 * scale, 14 * scale, glowHex, 0.22, 2);
        }
    }

    /** 发光蘑菇丛：几柄小伞 + 菌柄 + 菌盖辉光。 */
    public static void mushrooms(Graphics2D g, int cx, int baseY, int scale, long seed,
                                 int stemHex, int capHex, int capHi, int glowHex) {
        Random rnd = new Random(seed);
        int n = 3 + rnd.nextInt(3);
        for (int i = 0; i < n; i++) {
            int off = (i - n / 2) * 9 * scale + rnd.nextInt(5) - 2;
            int stemH = (8 + rnd.nextInt(7)) * scale;
            int capW = (5 + rnd.nextInt(4)) * scale;
            int bx = cx + off;
            rect(g, bx - scale, baseY - stemH, Math.max(2, 2 * scale), stemH, stemHex);
            // 菌盖（圆顶像素）
            for (int dy = 0; dy < capW; dy += 2) {
                double k = Math.sqrt(Math.max(0, 1 - Math.pow(dy / (double) capW, 2)));
                int half = (int) Math.round(capW * k) / 2 * 2;
                rect(g, bx - half, baseY - stemH - dy, half * 2, 2, dy < capW / 2 ? capHi : capHex);
            }
            // 菌盖斑点
            rect(g, bx - capW / 2, baseY - stemH - capW / 2, 2, 2, capHi);
            radialGlow(g, bx, baseY - stemH - capW / 3, 12 * scale, 10 * scale, glowHex, 0.30, 2);
        }
    }

    /** 极光帘幕：按列绘制竖向渐变 + 光线明暗条纹。 */
    public static void aurora(Graphics2D g, int baseY, int amp, double phase, int topHex, int midHex, int lowHex) {
        for (int x = 0; x < W; x += 2) {
            double w1 = baseY + amp * 0.55 * Math.sin(x * 0.0105 + 0.7 + phase)
                    + amp * 0.28 * Math.sin(x * 0.027 - 1.1 + phase * 0.6);
            double len = amp * 1.9 + amp * 0.8 * Math.sin(x * 0.016 + 2.2 + phase * 0.4);
            double env = 0.30 + 0.70 * Math.pow(0.5 + 0.5 * Math.sin(x * 0.0068 + 1.3), 1.5);
            double ray = 0.55 + 0.45 * Math.pow(0.5 + 0.5 * Math.sin(x * 0.105 + Math.sin(x * 0.031) * 2.2), 1.6);
            int yTop = (int) (w1 - len);
            for (int y = Math.max(0, yTop); y <= w1 && y < H; y += 2) {
                double k = (y - yTop) / Math.max(1, len);
                double a = (0.05 + 0.56 * Math.pow(k, 2.2)) * env * ray;
                int col = k < 0.45 ? mixHex(topHex, midHex, k / 0.45) : mixHex(midHex, lowHex, (k - 0.45) / 0.55);
                rectA(g, x, y, 2, 2, col, (int) Math.round(a * 255));
            }
        }
    }

    /** 带环行星：像素圆盘 + 横向云带 + 环（后半在星体后、前半压在星前）。 */
    public static void planet(Graphics2D g, int cx, int cy, int r) {
        radialGlow(g, cx, cy, r * 4, r * 4, 0x8A7BFF, 0.22, 4);
        radialGlow(g, cx, cy, r * 2, r * 2, 0xC0B0FF, 0.16, 4);
        double tilt = Math.toRadians(-16);
        double ct = Math.cos(tilt), st = Math.sin(tilt);
        double rx = r * 1.95, ry = r * 0.40;
        for (int i = 0; i < 720; i++) {
            double t = i / 720.0 * Math.PI * 2;
            if (Math.sin(t) > 0) {
                continue;
            }
            double ex = rx * Math.cos(t), ey = ry * Math.sin(t);
            int x = (int) (cx + ex * ct - ey * st) / 2 * 2;
            int y = (int) (cy + ex * st + ey * ct) / 2 * 2;
            int col = (i % 90 < 14) ? 0x5A4AC0 : 0x8E7CE8;
            rectA(g, x, y, 2, 2, col, 190);
        }
        for (int dy = -r; dy < r; dy += 2) {
            for (int dx = -r; dx < r; dx += 2) {
                int px = dx + 1, py = dy + 1;
                if (px * px + py * py > r * r) {
                    continue;
                }
                double band = 0.5 + 0.5 * Math.sin(py * 0.17 + Math.sin(px * 0.05) * 0.8);
                int col = mixHex(0xC8BEFF, 0x8C7AE6, band * 0.75);
                double lit = (px * 0.62 + py * 0.78) / r;
                if (lit > 0.25) {
                    col = mixHex(col, 0x4A3C9E, Math.min(0.78, (lit - 0.25) * 1.1));
                } else if (lit < -0.62) {
                    col = 0xEDE6FF;
                }
                int ex = px + r / 4, ey = py - r / 6;
                if (ex * ex + ey * ey * 4 < (r / 4) * (r / 4)) {
                    col = mixHex(col, 0xEDE6FF, 0.35);
                }
                rect(g, cx + dx, cy + dy, 2, 2, col);
            }
        }
        for (int i = 0; i < 720; i++) {
            double t = i / 720.0 * Math.PI * 2;
            if (Math.sin(t) <= 0) {
                continue;
            }
            double ex = rx * Math.cos(t), ey = ry * Math.sin(t);
            int x = (int) (cx + ex * ct - ey * st) / 2 * 2;
            int y = (int) (cy + ex * st + ey * ct) / 2 * 2;
            int col = (i % 90 < 14) ? 0x6A5AD0 : 0xB4A4FF;
            rectA(g, x, y, 2, 2, col, 240);
        }
    }

    public static void shootingStar(Graphics2D g, int x, int y, int len, double angDeg, int hex) {
        double a = Math.toRadians(angDeg);
        for (int i = 0; i < len; i += 2) {
            int px = (int) (x - Math.cos(a) * i) / 2 * 2;
            int py = (int) (y - Math.sin(a) * i) / 2 * 2;
            int alpha = (int) (255 * Math.pow(1 - i / (double) len, 1.5));
            int s = i < 4 ? 4 : 2;
            rectA(g, px, py, s, s, hex, alpha);
        }
    }

    /** 浮空岛剪影：平顶 + 倒锥岩体 + 顶部水晶 + 底部辉光。 */
    public static void floatingIsland(Graphics2D g, int cx, int topY, int w, int depth, int bodyHex, int hiHex,
                                      int rimHex, int glowHex, long seed) {
        Random rnd = new Random(seed);
        for (int dy = -4; dy <= 6; dy += 2) {
            double k = Math.sqrt(Math.max(0, 1 - (dy / 9.0) * (dy / 9.0)));
            int half = (int) (w / 2.0 * k) / 2 * 2;
            rect(g, cx - half, topY + dy, half * 2, 2, bodyHex);
            if (dy <= 0) {
                rectA(g, cx - half, topY + dy, half * 2, 2, hiHex, 190);
            }
        }
        for (int dy = 6; dy < depth; dy += 2) {
            double k = Math.pow(1 - dy / (double) depth, 1.55);
            int half = (int) (w / 2.0 * k) / 2 * 2;
            int jitter = (dy % 8 == 0 && half > 8) ? 2 : 0;
            rect(g, cx - half + jitter, topY + dy, Math.max(2, half * 2 - jitter * 2), 2, bodyHex);
            if (dy < depth * 0.45) {
                rectA(g, cx - half + jitter, topY + dy, 2, 2, rimHex, 170);
            }
        }
        for (int i = 0; i < 5; i++) {
            int fx = cx - w / 3 + rnd.nextInt(Math.max(1, w * 2 / 3)) / 2 * 2;
            int fy = topY + 10 + rnd.nextInt(Math.max(1, depth / 2)) / 2 * 2;
            rectA(g, fx, fy, 2, 4, hiHex, 110);
        }
        radialGlow(g, cx, topY + depth, w / 2, 14, glowHex, 0.30, 2);
        crystals(g, cx - w / 6, topY, 1, seed + 3, 0x2A2470, 0x8E7CE8, glowHex);
        crystals(g, cx + w / 5, topY, 1, seed + 9, 0x231F66, 0x6A5AD0, glowHex);
        for (int i = 0; i < 6; i++) {
            int gx = cx - w / 2 + 8 + i * (w - 16) / 5;
            rect(g, gx, topY - 4, 2, 4, mixHex(bodyHex, 0x3FE0C8, 0.55));
        }
    }

    /** 遗迹拱门剪影（带青色符文光点）。 */
    public static void ruinArch(Graphics2D g, int cx, int baseY, int h, int bodyHex, int rimHex, int glowHex) {
        int pw = 10;
        int left = cx - h * 30 / 100, right = cx + h * 30 / 100;
        for (int y = baseY - h; y < baseY; y += 2) {
            rect(g, left - pw / 2, y, pw, 2, bodyHex);
            rect(g, right - pw / 2, y, pw, 2, bodyHex);
            rectA(g, left - pw / 2, y, 2, 2, rimHex, 200);
            rectA(g, right - pw / 2, y, 2, 2, rimHex, 130);
        }
        int span = Math.max(2, Math.abs(left - cx)) + pw / 2;
        for (int i = 0; i < 22; i += 2) {
            int half = span / 2 * 2 - i;
            if (half <= 0) {
                break;
            }
            rect(g, cx - half, baseY - h - 10 + i, half * 2, 2, bodyHex);
            rectA(g, cx - half, baseY - h - 10 + i, half * 2, 2, rimHex, 160);
        }
        for (int k = 0; k < 4; k++) {
            int ry = baseY - h + 10 + k * (h - 24) / 4;
            rect(g, left - 2, ry, 4, 6, glowHex);
            rect(g, right - 2, ry, 4, 6, glowHex);
            radialGlow(g, left, ry + 3, 12, 12, glowHex, 0.35, 2);
            radialGlow(g, right, ry + 3, 12, 12, glowHex, 0.35, 2);
        }
        radialGlow(g, cx, baseY - h - 2, 20, 20, glowHex, 0.32, 2);
        rect(g, cx - 2, baseY - h - 4, 4, 4, glowHex);
    }

    /** 宝塔剪影：逐层收窄的塔身 + 翘檐屋顶 + 暖光窗格 + 塔刹。 */
    public static void pagoda(Graphics2D g, int cx, int baseY, int w, int tiers, int bodyHex, int rimHex, int warmHex) {
        int y = baseY;
        int bodyW = w;
        for (int t = 0; t < tiers; t++) {
            int bodyH = 22 - t * 2;
            int x0 = cx - bodyW / 2;
            rect(g, x0, y - bodyH, bodyW, bodyH, bodyHex);
            rect(g, x0, y - bodyH, 2, bodyH, rimHex);
            // 窗格（暖光 + 光晕）
            int winW = Math.max(4, bodyW / 5);
            for (int wx = x0 + 6; wx + winW <= x0 + bodyW - 6; wx += winW + 4) {
                rect(g, wx, y - bodyH + 6, winW, 8, warmHex);
                rect(g, wx + winW / 2 - 1, y - bodyH + 6, 2, 8, mixHex(warmHex, bodyHex, 0.55));
            }
            radialGlow(g, cx, y - bodyH + 10, bodyW / 2 + 10, bodyH, warmHex, 0.16, 2);
            // 翘檐屋顶：中间平、两端上翘
            int eaveW = bodyW + 18;
            for (int i = 0; i < 8; i += 2) {
                int inner = Math.max(4, eaveW - i * 2);
                int curl = i >= 4 ? 2 : 0;
                rect(g, cx - inner / 2, y - bodyH - 8 + i, inner, 2, mixHex(bodyHex, 0x000000, 0.15));
                rectA(g, cx - inner / 2, y - bodyH - 8 + i, inner, 2, rimHex, 90);
                if (i == 2) {
                    rect(g, cx - eaveW / 2 - 2, y - bodyH - 8 + i - curl, 4, 2, rimHex);
                    rect(g, cx + eaveW / 2 - 2, y - bodyH - 8 + i - curl, 4, 2, rimHex);
                }
            }
            rect(g, cx - eaveW / 2, y - bodyH - 10, eaveW, 2, bodyHex);
            rectA(g, cx - eaveW / 2, y - bodyH - 10, eaveW, 2, rimHex, 170);
            y -= bodyH + 10;
            bodyW = Math.max(14, bodyW - 12);
        }
        // 塔刹
        rect(g, cx - 1, y - 14, 2, 14, rimHex);
        rect(g, cx - 3, y - 8, 6, 2, rimHex);
        rect(g, cx - 2, y - 16, 4, 4, warmHex);
        radialGlow(g, cx, y - 14, 14, 14, warmHex, 0.30, 2);
    }

    /** 灯笼串：两柱之间下垂的灯串，每盏灯笼带暖光光晕。 */
    public static void lanternString(Graphics2D g, int x0, int y0, int x1, int y1, int sag, int count,
                                     int bodyHex, int hiHex, int glowHex) {
        // 灯线（抛物线）
        for (int x = x0; x <= x1; x += 2) {
            double k = (x - x0) / (double) Math.max(1, x1 - x0);
            int y = (int) (y0 + (y1 - y0) * k + Math.sin(k * Math.PI) * sag) / 2 * 2;
            rectA(g, x, y, 2, 2, 0x1A1424, 150);
        }
        for (int i = 0; i < count; i++) {
            double k = (i + 0.5) / count;
            int lx = (int) (x0 + (x1 - x0) * k) / 2 * 2;
            int ly = (int) (y0 + (y1 - y0) * k + Math.sin(k * Math.PI) * sag) / 2 * 2;
            // 吊绳 + 灯身 + 灯穗
            rect(g, lx, ly, 2, 4, 0x24141E);
            rect(g, lx - 4, ly + 4, 10, 2, mixHex(bodyHex, 0x000000, 0.35));
            rect(g, lx - 5, ly + 6, 12, 8, bodyHex);
            rect(g, lx - 3, ly + 6, 4, 8, hiHex);
            rect(g, lx - 4, ly + 14, 10, 2, mixHex(bodyHex, 0x000000, 0.35));
            rect(g, lx - 1, ly + 16, 2, 4, glowHex);
            radialGlow(g, lx + 1, ly + 10, 18, 16, glowHex, 0.34, 2);
        }
    }

    /** 宫灯立柱：深色灯杆 + 挑臂 + 挂着的一盏灯。 */
    public static void lanternPost(Graphics2D g, int x, int baseY, int h, int bodyHex, int rimHex, int warmHex) {
        rect(g, x - 2, baseY - h, 4, h, bodyHex);
        rectA(g, x - 2, baseY - h, 2, h, rimHex, 170);
        rect(g, x - 10, baseY - h - 2, 16, 3, bodyHex);
        int lx = x - 9, ly = baseY - h + 1;
        rect(g, lx, ly, 2, 4, bodyHex);
        rect(g, lx - 4, ly + 4, 10, 10, warmHex);
        rect(g, lx - 2, ly + 4, 3, 10, mixHex(warmHex, 0xFFFFFF, 0.55));
        rect(g, lx - 4, ly + 14, 10, 2, mixHex(warmHex, bodyHex, 0.6));
        rect(g, lx - 1, ly + 16, 2, 4, warmHex);
        radialGlow(g, lx + 1, ly + 9, 22, 20, warmHex, 0.38, 2);
        // 基座
        rect(g, x - 5, baseY - 4, 10, 4, bodyHex);
    }

    /** 城市天际线：一排高低错落的楼体 + 霓虹窗点 + 天台天线与航标灯。 */
    public static void skyline(Graphics2D g, int baseY, long seed, int minH, int maxH, int bodyHex, int rimHex,
                               int winA, int winB, int beacons) {
        Random rnd = new Random(seed);
        int x = -4;
        while (x < W) {
            int bw = 24 + rnd.nextInt(20) * 2;
            int bh = minH + rnd.nextInt(Math.max(1, (maxH - minH) / 2)) * 2;
            int top = baseY - bh;
            rect(g, x, top, bw, bh + 60, bodyHex);
            rect(g, x, top, bw, 2, rimHex);
            rect(g, x, top, 2, bh, rimHex);
            // 霓虹窗点
            for (int wy = top + 6; wy < baseY - 6; wy += 6) {
                for (int wx = x + 4; wx < x + bw - 4; wx += 6) {
                    double r = rnd.nextDouble();
                    if (r < 0.30) {
                        rectA(g, wx, wy, 3, 3, r < 0.15 ? winA : winB, 170 + rnd.nextInt(70));
                    }
                }
            }
            // 天台天线 + 航标灯
            if (rnd.nextDouble() < 0.5) {
                int ax = x + bw / 2;
                int ah = 8 + rnd.nextInt(8) * 2;
                rect(g, ax, top - ah, 2, ah, rimHex);
                rect(g, ax - 2, top - ah - 2, 6, 2, beacons);
                radialGlow(g, ax + 1, top - ah, 8, 8, beacons, 0.45, 2);
            }
            // 竖向霓虹招牌
            if (rnd.nextDouble() < 0.28) {
                int sx = x + 4 + rnd.nextInt(Math.max(1, bw - 12));
                int sh = 10 + rnd.nextInt(10) * 2;
                rect(g, sx, top + 8, 4, sh, rnd.nextBoolean() ? winA : winB);
                radialGlow(g, sx + 2, top + 8 + sh / 2, 10, sh, winA, 0.20, 2);
            }
            x += bw + 2 + rnd.nextInt(3) * 2;
        }
    }

    /** 霓虹落日：带水平断条的圆盘 + 双色光晕（赛博都市主题）。 */
    public static void neonSun(Graphics2D g, int cx, int cy, int r, int hiHex, int loHex, int haloHex) {
        radialGlow(g, cx, cy, r * 4, r * 4, haloHex, 0.22, 4);
        radialGlow(g, cx, cy, r * 2, r * 2, 0xFF5AC8, 0.16, 4);
        for (int dy = -r; dy < r; dy += 2) {
            for (int dx = -r; dx < r; dx += 2) {
                int px = dx + 1, py = dy + 1;
                if (px * px + py * py > r * r) {
                    continue;
                }
                double k = (py + r) / (2.0 * r);
                if (k > 0.55 && ((py / 6) % 2 == 0)) {
                    continue;                              // 下半部水平断条
                }
                int col = mixHex(hiHex, loHex, k);
                rect(g, cx + dx, cy + dy, 2, 2, col);
            }
        }
    }

    /** 火山剪影：截顶锥体 + 火山口辉光 + 熔岩流 + 烟柱。 */
    public static void volcano(Graphics2D g, int cx, int baseY, int w, int h, int bodyHex, int rimHex,
                               int lavaHex, int lavaHi, long seed) {
        Random rnd = new Random(seed);
        int topHalf = Math.max(8, w / 7);
        int topY = baseY - h;
        for (int y = topY; y < baseY; y += 2) {
            double k = (y - topY) / (double) (baseY - topY);
            int half = (int) (topHalf + (w / 2 - topHalf) * Math.pow(k, 0.85)) / 2 * 2;
            rect(g, cx - half, y, half * 2, 2, bodyHex);
            rectA(g, cx - half, y, 2, 2, rimHex, 190);
            if ((y / 2) % 7 == 0) {
                rectA(g, cx + half / 3, y, Math.max(2, half / 2), 2, mixHex(bodyHex, 0x000000, 0.25), 120);
            }
        }
        // 火山口
        rect(g, cx - topHalf, topY - 2, topHalf * 2, 4, rimHex);
        rect(g, cx - topHalf + 4, topY - 2, Math.max(4, topHalf * 2 - 8), 2, lavaHi);
        radialGlow(g, cx, topY - 4, w / 3, 26, lavaHex, 0.42, 4);
        radialGlow(g, cx, topY - 4, w / 2, 40, lavaHex, 0.20, 4);
        // 熔岩流：两条自火山口沿坡面蜿蜒而下的亮线
        for (int s = 0; s < 2; s++) {
            double dir = s == 0 ? -1 : 1;
            double x = cx + dir * (topHalf * 0.5);
            double y = topY + 4;
            int len = (int) (h * (0.55 + rnd.nextDouble() * 0.3));
            for (int i = 0; i < len; i += 2) {
                double k = i / (double) len;
                x += dir * (0.3 + k * 0.7) + Math.sin(i * 0.4 + s * 2.0) * dir * 0.5;
                y += 2;
                rectA(g, (int) x / 2 * 2, (int) y / 2 * 2, 2, 2, lavaHi, 230);
                rectA(g, (int) x / 2 * 2 - 2, (int) y / 2 * 2, 2, 2, lavaHex, 170);
                if (i % 6 == 0) {
                    radialGlow(g, (int) x, (int) y, 8, 8, lavaHex, 0.35, 2);
                }
            }
        }
        // 烟柱
        for (int i = 0; i < 4; i++) {
            radialGlow(g, cx + (i % 2 == 0 ? -1 : 1) * i * 6, topY - 18 - i * 14, 20 + i * 6, 14 + i * 4,
                    0x6A2E34, 0.16, 4);
        }
    }

    /** 熔岩池：贴地的发光熔岩带（外圈暗红 → 内圈橙 → 亮芯）。 */
    public static void lavaPool(Graphics2D g, int cx, int y, int rx, int ry, int edgeHex, int midHex, int coreHex) {
        radialGlow(g, cx, y, rx, ry * 3, midHex, 0.30, 4);
        radialGlow(g, cx, y, rx * 3 / 4, ry, edgeHex, 0.85, 4);
        radialGlow(g, cx, y, rx / 2, Math.max(4, ry * 2 / 3), midHex, 0.95, 4);
        radialGlow(g, cx, y, rx / 3, Math.max(2, ry / 2), coreHex, 0.95, 2);
    }

    /** 前景枝叶：从角落伸出的深色枝条 + 叶簇（带一点轮廓光）。 */
    public static void foregroundBranch(Graphics2D g, int ox, int oy, boolean right, int dark, int body, int rim) {
        int dir = right ? -1 : 1;
        for (int i = 0; i < 150; i += 2) {
            int x = ox + dir * i;
            int y = oy + (int) (i * 0.30 + Math.sin(i * 0.05) * 8);
            int thick = Math.max(2, 10 - i / 18);
            rect(g, x, y, 2, thick / 2 * 2, dark);
            rectA(g, x, y, 2, 2, body, 200);
        }
        Random rnd = new Random(ox + 5);
        for (int i = 10; i < 140; i += 18) {
            int bx = ox + dir * i;
            int by = oy + (int) (i * 0.30 + Math.sin(i * 0.05) * 8);
            for (int k = 0; k < 3; k++) {
                int lx = bx + dir * (rnd.nextInt(14) - 4);
                int ly = by + 10 + rnd.nextInt(26);
                int r = 8 + rnd.nextInt(10);
                for (int yy = -r; yy <= r; yy += 2) {
                    int half = (int) Math.sqrt(Math.max(0, r * r - yy * yy * 1.7)) / 2 * 2;
                    rect(g, lx - half, ly + yy, half * 2, 2, rnd.nextBoolean() ? dark : body);
                }
                rectA(g, lx - r / 2, ly - r / 2, 4, 2, rim, 150);
            }
        }
    }

    /** 前景雪堆：圆润雪丘 + 顶部高光 + 底部蓝影。 */
    public static void snowDrift(Graphics2D g, int cx, int w, int h, int hi, int mid, int shade) {
        for (int gy = -h; gy <= 10; gy += 2) {
            double k = Math.sqrt(Math.max(0, 1 - (gy / (double) h) * (gy / (double) h)));
            int half = (int) (w / 2.0 * k) / 2 * 2;
            if (half < 2) {
                continue;
            }
            int col = gy < -h * 0.55 ? hi : (gy < 0 ? mid : shade);
            rect(g, cx - half, H + gy, half * 2, 2, col);
            if (gy == (int) (-h * 0.5) / 2 * 2) {
                rectA(g, cx - half + 6, H + gy, Math.max(4, half), 2, 0xFFFFFF, 180);
            }
        }
    }

    // ===================== 动态粒子（每帧） =====================

    public static void fireflies(Graphics2D g, double t, int count, long seed, int x0, int x1, int y0, int y1,
                                 int glowHex, int coreHex, int size) {
        Random rnd = new Random(seed);
        for (int i = 0; i < count; i++) {
            double bx = x0 + rnd.nextDouble() * (x1 - x0);
            double by = y0 + rnd.nextDouble() * (y1 - y0);
            double ph = rnd.nextDouble() * Math.PI * 2;
            double sp = 0.25 + rnd.nextDouble() * 0.35;
            int x = (int) (bx + Math.sin(t * sp + ph) * 18) / 2 * 2;
            int y = (int) (by + Math.sin(t * sp * 1.4 + ph * 2) * 10) / 2 * 2;
            double pulse = 0.55 + 0.45 * Math.sin(t * 1.4 + ph * 3);
            drawGlow(g, x, y, 5 * size, 5 * size, glowHex, 0.34 * pulse);
            drawGlow(g, x, y, 3 * size, 3 * size, coreHex, 0.45 * pulse);
            rect(g, x, y, 2, 2, coreHex);
        }
    }

    /** 飘雪：远中近三层视差，近层雪花更大更亮。 */
    public static void snow(Graphics2D g, double t, int count, long seed) {
        Random rnd = new Random(seed);
        for (int i = 0; i < count; i++) {
            double depth = rnd.nextDouble();
            double sp = 0.4 + depth * 1.3;
            double bx = rnd.nextDouble() * (W + 40);
            double ph = rnd.nextDouble() * Math.PI * 2;
            double phaseY = rnd.nextDouble() * (H + 20);
            int x = (int) ((bx - t * sp * 10 + Math.sin(t * 0.8 + ph) * 14) % (W + 40));
            if (x < 0) {
                x += W + 40;
            }
            int y = (int) ((phaseY + t * sp * 26) % (H + 20));
            int s = depth > 0.86 ? 4 : 2;
            rectA(g, x / 2 * 2, y / 2 * 2, s, s, 0xFFFFFF, 70 + (int) (depth * 150));
        }
    }

    /** 飘落的花瓣 / 孢子 / 纸屑：简单小方块粒子，缓慢横移并上下浮动。 */
    public static void petals(Graphics2D g, double t, int count, long seed, int[] hex,
                              int x0, int x1, int y0, int y1) {
        Random rnd = new Random(seed);
        int span = Math.max(1, x1 - x0);
        for (int i = 0; i < count; i++) {
            double bx = x0 + rnd.nextDouble() * span;
            double by = y0 + rnd.nextDouble() * (y1 - y0);
            double ph = rnd.nextDouble() * Math.PI * 2;
            double drift = rnd.nextDouble() * 40;
            int x = (int) (bx - (t * 8 + drift)) % span;
            if (x < 0) {
                x += span;
            }
            x += (int) (Math.sin(t * 1.1 + ph) * 12);
            int y = (int) (by + Math.cos(t * 0.8 + ph) * 10) / 2 * 2;
            if (y < 0 || y >= H) {
                continue;
            }
            rectA(g, x / 2 * 2, y, 4, 2, hex[rnd.nextInt(hex.length)], 160);
            rectA(g, x / 2 * 2 + 2, y + 2, 2, 2, hex[rnd.nextInt(hex.length)], 120);
        }
    }

    /** 余烬：橙红火星自下而上飘升，边升边左右摆动并明灭。 */
    public static void embers(Graphics2D g, double t, int count, long seed, int x0, int x1, int y0, int y1,
                              int hotHex, int midHex) {
        Random rnd = new Random(seed);
        int span = Math.max(1, x1 - x0);
        int rise = Math.max(1, y1 - y0);
        for (int i = 0; i < count; i++) {
            double bx = x0 + rnd.nextDouble() * span;
            double phase = rnd.nextDouble();
            double ph = rnd.nextDouble() * Math.PI * 2;
            double speed = 0.18 + rnd.nextDouble() * 0.30;
            double k = (phase + t * speed) % 1.0;           // 0 底部 → 1 顶部
            int x = (int) (bx + Math.sin(t * 1.3 + ph + k * 5) * 12) / 2 * 2;
            int y = (int) (y1 - k * rise) / 2 * 2;
            double fade = Math.sin(k * Math.PI);
            int alpha = (int) (200 * fade);
            rectA(g, x, y, 2, 2, k > 0.55 ? hotHex : midHex, Math.max(0, alpha));
            if (i % 4 == 0) {
                drawGlow(g, x, y, 6, 6, midHex, 0.30 * fade);
            }
        }
    }

    /** 金币柔光：每帧两枚交替呼吸，托一托金币的可读性。 */
    public static void coinGlow(Graphics2D g, int x, int y, long frame, double phase) {
        double pulse = 0.16 + 0.06 * Math.sin(frame * 0.12 + phase);
        drawGlow(g, x + 18, y + 18, 26, 26, 0xFFD35C, pulse);
    }

    // ===================== 地面 / 平台 / 前景 =====================

    /**
     * 主题地面：表层（颜色 {@code grass[0..3]}：高光 / 主色 / 暗部 / 底缘）+ 泥土层
     * （{@code dirt[0..3]}：高光 / 主色 / 暗部 / 底缘），按 {@code decor} 加表层装饰。
     */
    public static void ground(Graphics2D g, int[] grass, int[] dirt, GroundDecor decor, long seed) {
        Random rnd = new Random(seed);
        // 表层（540 起约 12px，底缘参差）
        for (int x = 0; x < W; x += 2) {
            int fringe = 10 + ((x / 2 * 7 + (int) seed) % 3) * 2;
            rect(g, x, GROUND, 2, 3, grass[0]);
            rect(g, x, GROUND + 3, 2, fringe - 3, grass[1]);
            if (rnd.nextDouble() < 0.42) {
                rect(g, x, GROUND + 4 + rnd.nextInt(3), 2, 2, grass[0]);
            }
            if (rnd.nextDouble() < 0.34) {
                rect(g, x, GROUND + 6 + rnd.nextInt(Math.max(1, fringe - 6)), 2, 3, grass[2]);
            }
            rect(g, x, GROUND + fringe, 2, 3, grass[3]);
        }
        // 表层草尖（冒出地面线的像素簇）
        for (int x = 4; x < W - 4; x += 6) {
            if (rnd.nextDouble() < 0.55) {
                int h = 2 + rnd.nextInt(2) * 2;
                rect(g, x, GROUND - h, 2, h, rnd.nextBoolean() ? grass[1] : grass[2]);
                rect(g, x, GROUND - h, 2, 2, grass[0]);
            }
        }
        // 泥土
        for (int x = 0; x < W; x += 2) {
            rect(g, x, GROUND + 12, 2, H - GROUND - 12, dirt[1]);
        }
        // 地层线
        for (int x = 0; x < W; x += 2) {
            int y1 = GROUND + 24 + ((x / 2 * 5) % 3) * 2;
            rectA(g, x, y1, 2, 2, dirt[2], 150);
            int y2 = GROUND + 40 + ((x / 2 * 3) % 4) * 2;
            rectA(g, x, y2, 2, 2, dirt[2], 110);
        }
        // 碎石颗粒
        for (int i = 0; i < 180; i++) {
            int x = rnd.nextInt(W / 2) * 2;
            int y = GROUND + 14 + rnd.nextInt((H - GROUND - 20) / 2) * 2;
            int col = rnd.nextBoolean() ? dirt[0] : dirt[2];
            int w = rnd.nextBoolean() ? 2 : 4;
            rectA(g, x, y, w, 2, col, 150);
        }
        for (int i = 0; i < 16; i++) {
            int x = rnd.nextInt(W / 2 - 2) * 2;
            int y = GROUND + 20 + rnd.nextInt(14) * 2;
            rect(g, x, y, 4, 3, dirt[3]);
            rect(g, x, y, 2, 2, dirt[0]);
        }
        paintGroundDecor(g, grass, decor);
    }

    private static void paintGroundDecor(Graphics2D g, int[] grass, GroundDecor decor) {
        switch (decor) {
            case FLOWERS -> {
                int[] fx = {64, 132, 288, 462, 618, 744};
                int[] petal = {0xFFF3F0, 0xFFD9E8, 0xFFF0A8, 0xFFF3F0, 0xEBD8FF, 0xFFD9E8};
                for (int i = 0; i < fx.length; i++) {
                    int x = fx[i];
                    rect(g, x + 2, GROUND - 8, 2, 8, grass[2]);
                    rect(g, x, GROUND - 12, 2, 4, petal[i]);
                    rect(g, x + 4, GROUND - 12, 2, 4, petal[i]);
                    rect(g, x, GROUND - 10, 6, 2, petal[i]);
                    rect(g, x + 2, GROUND - 10, 2, 2, 0xFFD35C);
                }
            }
            case MUSHROOMS -> {
                int[] fx = {66, 182, 318, 470, 602, 738};
                int[] sizes = {6, 4, 8, 5, 7, 4};
                for (int i = 0; i < fx.length; i++) {
                    int x = fx[i];
                    int w = sizes[i];
                    rectA(g, x + w / 2 - 1, GROUND - 6, 2, 6, 0xCFEFD8, 235);
                    rectA(g, x, GROUND - 9, w, 3, 0x7FF0C0, 230);
                    rectA(g, x + 1, GROUND - 11, Math.max(2, w - 2), 2, 0xC8FFE4, 240);
                    drawGlow(g, x + w / 2, GROUND - 9, 9, 8, 0x4FE0A8, 0.34);
                }
            }
            case EMBERS -> {
                int[] fx = {52, 124, 214, 296, 388, 474, 556, 642, 720, 768};
                for (int i = 0; i < fx.length; i++) {
                    int x = fx[i];
                    int y = GROUND - 4 - (i % 3) * 2;
                    rectA(g, x, y, 4, 2, 0xFFB24A, 230);
                    rectA(g, x + 2, y + 2, 2, 2, 0xFF6A2A, 210);
                    drawGlow(g, x + 2, y + 1, 10, 8, 0xFF7A2A, 0.36);
                }
            }
            case NEON -> {
                int[] fx = {40, 150, 260, 352, 448, 548, 650, 756};
                int[] cols = {0x4FE8FF, 0xFF5AC8};
                for (int i = 0; i < fx.length; i++) {
                    int x = fx[i];
                    int c = cols[i % 2];
                    rectA(g, x, GROUND - 4, 12, 2, c, 235);
                    rectA(g, x + 2, GROUND - 6, 2, 2, c, 235);
                    rectA(g, x + 8, GROUND - 6, 2, 2, c, 235);
                    drawGlow(g, x + 6, GROUND - 4, 12, 8, c, 0.34);
                }
            }
            case NONE, SNOW -> {
                // 荒原 / 雪地：不加表层装饰
            }
        }
    }

    /**
     * 主题平台：表层草皮 / 晶体盖 + 土层主体 + 底部收边；
     * {@code crystal == true} 时底部垂挂发光冰锥（颜色 {@code accentHex}），否则垂挂藤根。
     */
    public static void platform(Graphics2D g, int x, int y, int w, int h, int[] grass, int[] dirt, long seed,
                                boolean crystal, int accentHex) {
        Random rnd = new Random(seed);
        for (int dx = 0; dx < w; dx += 2) {
            int tuft = ((dx / 2 + (int) seed) % 5 == 0) ? 2 : 0;
            rect(g, x + dx, y - tuft, 2, 8 + tuft, grass[1]);
            rect(g, x + dx, y - tuft, 2, 2, grass[0]);
            if (rnd.nextDouble() < 0.3) {
                rect(g, x + dx, y + 6 + rnd.nextInt(2), 2, 2, grass[2]);
            }
            rect(g, x + dx, y + 9, 2, 2, grass[3]);
        }
        for (int dy = 10; dy < h; dy += 2) {
            int inset = 0;
            if (dy >= h - 6) {
                inset = dy >= h - 2 ? 6 : 2;
            }
            rect(g, x + inset, y + dy, w - inset * 2, 2, dy >= h - 4 ? dirt[2] : dirt[1]);
            if (dy == 10 || dy == 12) {
                rectA(g, x + inset, y + dy, w - inset * 2, 2, dirt[0], 110);
            }
        }
        // 土层颗粒
        for (int i = 0; i < w / 6; i++) {
            int px = x + 4 + rnd.nextInt(Math.max(1, w - 8)) / 2 * 2;
            int py = y + 12 + rnd.nextInt(Math.max(1, h - 16)) / 2 * 2;
            rectA(g, px, py, 2, 2, rnd.nextBoolean() ? dirt[0] : dirt[2], 160);
        }
        // 底缘阴影
        for (int dx = 8; dx < w - 8; dx += 2) {
            rect(g, x + dx, y + h - 2, 2, 2, dirt[3]);
        }
        if (crystal) {
            // 发光冰锥 / 熔岩滴
            for (int i = 0; i < 3; i++) {
                int ix = x + 12 + i * (w - 24) / 2;
                int len = 6 + rnd.nextInt(4) * 2;
                for (int k = 0; k < len; k += 2) {
                    int half = Math.max(0, (len - k) / 4);
                    rect(g, ix - half, y + h + k - 2, 2 + half * 2, 2,
                            k == 0 ? accentHex : mixHex(accentHex, 0xFFFFFF, 0.45));
                }
                radialGlow(g, ix, y + h + 2, 10, 12, accentHex, 0.30, 2);
            }
        } else {
            // 垂根 / 藤蔓
            for (int i = 0; i < 2 + rnd.nextInt(2); i++) {
                int vx = x + 10 + rnd.nextInt(Math.max(1, w - 20)) / 2 * 2;
                int len = 6 + rnd.nextInt(3) * 4;
                for (int k = 0; k < len; k += 2) {
                    rectA(g, vx + (k / 4) * 2, y + h + k - 2, 2, 2, grass[3], 220);
                    if (k == len - 2) {
                        rectA(g, vx + (k / 4) * 2 - 2, y + h + k, 2, 2, grass[2], 220);
                    }
                }
            }
        }
    }

    /** 前景草叶：按高度弯曲摆动，根部深、叶尖亮；{@code snowTip} 时叶尖挂雪。 */
    public static void grassBlades(Graphics2D g, int x0, int x1, int baseY, int minH, int maxH, long seed,
                                   double t, int dark, int mid, int hi, boolean snowTip) {
        Random rnd = new Random(seed);
        for (int x = x0; x < x1; x += 2 + rnd.nextInt(3)) {
            int h = minH + rnd.nextInt(Math.max(1, maxH - minH + 1));
            double ph = rnd.nextDouble() * Math.PI * 2;
            double amp = 3 + rnd.nextDouble() * 4;
            for (int i = 0; i < h; i += 2) {
                double k = i / (double) h;
                int xo = (int) Math.round(Math.pow(k, 2) * amp * Math.sin(t * 1.7 + ph + k * 1.6)) / 2 * 2;
                int col = k < 0.45 ? dark : (k < 0.8 ? mid : hi);
                rect(g, x + xo, baseY - i, 2, 2, col);
                if (snowTip && k > 0.88) {
                    rect(g, x + xo, baseY - i, 2, 2, 0xF4FBFF);
                }
            }
        }
    }

    /** 前景条：只渲染指定矩形区域，存入图片并记录左上角偏移。 */
    public static SceneTheme.Strip strip(int x, int y, int w, int h, double swayAmp, double phase,
                                         Consumer<Graphics2D> painter) {
        BufferedImage im = new BufferedImage(w, h, BufferedImage.TYPE_INT_ARGB);
        Graphics2D g = im.createGraphics();
        try {
            g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_OFF);
            g.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_OFF);
            g.translate(-x, -y);
            painter.accept(g);
        } finally {
            g.dispose();
        }
        return new SceneTheme.Strip(im, x, y, swayAmp, phase);
    }

    /** 四角轻压暗的暗角覆盖层（全局缓存一次）。 */
    public static BufferedImage vignette() {
        BufferedImage im = new BufferedImage(W, H, BufferedImage.TYPE_INT_ARGB);
        Graphics2D g = im.createGraphics();
        try {
            radialGlow(g, 0, 0, 300, 240, 0x000000, 0.34, 4);
            radialGlow(g, W, 0, 300, 240, 0x000000, 0.34, 4);
            radialGlow(g, 0, H, 260, 200, 0x000000, 0.30, 4);
            radialGlow(g, W, H, 260, 200, 0x000000, 0.30, 4);
        } finally {
            g.dispose();
        }
        return im;
    }
}
