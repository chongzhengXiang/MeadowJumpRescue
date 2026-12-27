package mygame.view.scene;

import static mygame.view.scene.SceneArt.*;

import java.awt.Graphics2D;
import java.util.List;

/**
 * 主题 7 · 灯火庭院（随机场景池）。
 *
 * <p>靛紫夜空 → 绛紫 → 暖赭色地平线，淡金圆月；两道红灯笼串横跨天空，中景右侧是亮着
 * 暖窗的三层宝塔，左侧是带瓦檐与月洞门的庭院围墙、两盏宫灯立柱；地面为暖色石砖配
 * 小暖花，平台垂挂藤根；动效为暖色流萤与红金纸屑。</p>
 */
public final class LanternScene extends SceneTheme {

    private static final int[] GRASS = {0xE8C88A, 0xC29A62, 0x8E6E48, 0x5E4634};
    private static final int[] DIRT = {0x7A5A48, 0x5A4038, 0x3E2C2A, 0x281C1E};
    private static final int WARM = 0xFFC870;

    public LanternScene() {
        super("lantern", "灯火庭院");
    }

    @Override
    public int[] grassColors() {
        return GRASS.clone();
    }

    @Override
    public int[] dirtColors() {
        return DIRT.clone();
    }

    @Override
    public long terrainSeed() {
        return 59L;
    }

    @Override
    protected void paintBackdrop(Graphics2D g) {
        // 1) 天空：靛紫 → 绛紫 → 暖赭
        sky(g, new int[]{0x0A0820, 0x181034, 0x2E1A4C, 0x56265A, 0x8A3E5A, 0xC86A54},
                new double[]{0, 0.26, 0.52, 0.72, 0.88, 1.0}, GROUND);
        // 2) 星点 + 淡金圆月
        stars(g, 701L, 110, 360, new int[]{0x9A8AC8, 0xC8B0E8, 0xFFE8D0}, 660, 96, 70);
        sparkle(g, 120, 70, 2, 0xFFE0C8);
        sparkle(g, 330, 44, 3, 0xFFF0E0);
        sparkle(g, 520, 100, 2, 0xE8D0FF);
        moon(g, 660, 96, 26, 0xFFF2CC, 0xE8CE9C, 0xFFFDF0, 0xFFD8A0);
        // 3) 暮云（紫灰 → 暖粉橙）
        g.drawImage(cloud(220, 54, 711L, 0x4A2A5A, 0x301C44, 0x201232, 0xB06A8A), 60, 150, null);
        g.drawImage(cloud(160, 42, 713L, 0x5A3060, 0x3A2048, 0x261434, 0xD88A8A), 420, 118, null);
        g.drawImage(cloud(260, 48, 717L, 0x7A3A5E, 0x4E2848, 0x341C36, 0xF0A078), 560, 330, null);
        g.drawImage(cloud(200, 42, 719L, 0x5A3060, 0x3A2048, 0x261434, 0xD88A8A), 10, 400, null);
        // 4) 远山（紫褐，带暖雾）
        mountains(g, 462, 80, 721L, 0x4A2A54, 0x8A5078, 0, 0, false, 1.0);
        radialGlow(g, 300, 464, 340, 40, 0xE08A6A, 0.20, 4);
        radialGlow(g, 640, 460, 300, 36, 0xF0A070, 0.16, 4);
        // 5) 中山 + 高处的两串灯笼（跨在天空中景）
        mountains(g, 496, 56, 722L, 0x2E1A40, 0x5E3660, 0, 0, false, 1.0);
        lanternString(g, 40, 180, 400, 214, 46, 7, 0xE8503C, 0xFF9A6A, 0xFFB05A);
        lanternString(g, 420, 150, 780, 168, 40, 7, 0xF0603C, 0xFFB07A, 0xFFC060);
        // 宝塔立在中山脊上（右边地标）
        pagoda(g, 668, 498, 56, 3, 0x2A1838, 0x6A4070, WARM);
        // 庭院树与松
        tree(g, 300, 508, 82, 0x1E1230, 0x4A2E58, 0xD88A6A);
        pine(g, 56, 502, 46, 0x1E1230, 0x4A3058, 0);
        pine(g, 236, 502, 40, 0x1E1230, 0x4A3058, 0);
        // 6) 近山暗脊 + 庭院围墙（瓦檐 + 月洞门）、宫灯立柱、近处灯串
        mountains(g, 524, 40, 723L, 0x1A0E2A, 0x3E2450, 0, 0, false, 1.0);
        courtyardWall(g, 16, 492, 240, 34, 0x1E1230, 0x2A1838, 0x5A3A6A, 136);
        lanternPost(g, 330, 526, 96, 0x1A0E2A, 0x4A2E58, WARM);
        lanternPost(g, 476, 526, 86, 0x1A0E2A, 0x4A2E58, WARM);
        lanternString(g, 40, 336, 390, 360, 34, 6, 0xE8503C, 0xFF9A6A, 0xFFB05A);
        // 7) 庭院暖雾
        radialGlow(g, 400, 524, 560, 28, 0xFFB070, 0.20, 4);
    }

    /** 庭院围墙：墙身 + 瓦檐（一串瓦当）+ 透出暖光的圆形月洞门。 */
    private static void courtyardWall(Graphics2D g, int x, int y, int w, int h,
                                      int bodyHex, int eaveHex, int eaveHi, int gateCx) {
        rect(g, x, y, w, h, bodyHex);
        rect(g, x + 2, y, 2, h, mixHex(bodyHex, eaveHi, 0.35));
        // 瓦檐：一排瓦当 + 檐口亮线
        for (int tx = x; tx < x + w; tx += 16) {
            rect(g, tx + 2, y - 8, 10, 8, eaveHex);
            rect(g, tx + 2, y - 8, 10, 2, eaveHi);
        }
        rect(g, x - 4, y, w + 8, 3, eaveHex);
        rect(g, x - 4, y, w + 8, 2, eaveHi);
        // 月洞门：门洞内透出庭院暖光
        int gy = y + h / 2 + 2;
        int r = Math.min(18, h / 2 + 2);
        for (int dy = -r; dy <= r; dy += 2) {
            int half = (int) Math.sqrt(Math.max(0, r * r - dy * dy)) / 2 * 2;
            double k = (dy + r) / (2.0 * r);
            int col = mixHex(0xFFE0A0, 0xFF9A5A, k);
            rect(g, gateCx - half, gy + dy, half * 2, 2, col);
        }
        // 门洞拱边
        for (int i = 0; i < 24; i += 2) {
            double ang = Math.PI * (i / 24.0);
            int px = gateCx - (int) Math.round(Math.cos(ang) * (r + 2)) / 2 * 2;
            int py = gy - (int) Math.round(Math.sin(ang) * (r + 2)) / 2 * 2;
            rect(g, px, py, 2, 2, eaveHi);
        }
        radialGlow(g, gateCx, gy, 42, 32, WARM, 0.30, 2);
    }

    @Override
    public void paintAir(Graphics2D g, long frame) {
        double t = time(frame);
        fireflies(g, t + 2.0, 14, 731L, 60, 740, 360, 520, 0xFFD27A, 0xFFF6D0, 1);
        petals(g, t + 1.2, 14, 733L, new int[]{0xFFB0A0, 0xFFD8A0, 0xFFF0C0}, 0, W, 220, 520);
    }

    @Override
    protected void buildForeground(List<Strip> out) {
        out.add(strip(0, 480, 110, 120, 1.6, 0.5, g -> grassBlades(g, -4, 108, H, 28, 82, 371L,
                1.6, 0x140B20, 0x2A1838, 0x4E2E56, false)));
        out.add(strip(690, 480, 110, 120, 1.6, 2.3, g -> grassBlades(g, 684, 804, H, 26, 78, 373L,
                1.6, 0x140B20, 0x2A1838, 0x4E2E56, false)));
        out.add(strip(0, 566, 800, 34, 1.6, 3.5, g -> grassBlades(g, 0, 800, H, 6, 18, 377L,
                1.6, 0x1E1230, 0x3A2448, 0x5E3A60, false)));
    }
}
