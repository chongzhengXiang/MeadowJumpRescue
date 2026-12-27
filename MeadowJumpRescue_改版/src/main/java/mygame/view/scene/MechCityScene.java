package mygame.view.scene;

import static mygame.view.scene.SceneArt.*;

import java.awt.Graphics2D;
import java.util.List;

/**
 * 主题 8 · 机械都市（随机场景池）。
 *
 * <p>近黑蓝 → 深靛 → 紫红霓虹地平线；条纹霓虹落日、两层带霓虹窗与天台航标灯的城市天际线、
 * 三根霓虹信号塔与一条横贯画面的发光高架轨道；地面为霓虹描边的钢制甲板，平台垂挂
 * 能量冰锥；动效为青/品红数据光点与飘散的霓虹纸屑。</p>
 */
public final class MechCityScene extends SceneTheme {

    private static final int[] GRASS = {0xBFF4FF, 0x4FA8D8, 0x2A5E8E, 0x17324E};
    private static final int[] DIRT = {0x3A4668, 0x2A3450, 0x1C2438, 0x101624};

    public MechCityScene() {
        super("mech-city", "机械都市");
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
    public GroundDecor groundDecor() {
        return GroundDecor.NEON;
    }

    @Override
    public boolean crystalPlatforms() {
        return true;
    }

    @Override
    public int accentColor() {
        return 0x4FE8FF;
    }

    @Override
    public long terrainSeed() {
        return 61L;
    }

    @Override
    protected void paintBackdrop(Graphics2D g) {
        // 1) 天空：近黑蓝 → 深靛 → 紫红地平线
        sky(g, new int[]{0x05070F, 0x0B1024, 0x141C3C, 0x1E2A5A, 0x3A2A6E, 0x6A2A7E},
                new double[]{0, 0.24, 0.48, 0.70, 0.88, 1.0}, GROUND);
        // 2) 星点 + 条纹霓虹落日
        stars(g, 801L, 80, 320, new int[]{0x6A78B8, 0x9AA8E8, 0xD8E0FF}, 620, 170, 110);
        sparkle(g, 120, 64, 2, 0xBFE8FF);
        sparkle(g, 350, 42, 3, 0xFFC8F0);
        sparkle(g, 470, 110, 2, 0xE0E8FF);
        neonSun(g, 620, 170, 56, 0xFFE0A0, 0xFF5AC8, 0xFF5AC8);
        // 3) 霓虹雾（左青右品红）
        radialGlow(g, 160, 210, 240, 150, 0x2A8AD8, 0.18, 4);
        radialGlow(g, 680, 300, 240, 150, 0xD83AA8, 0.14, 4);
        // 4) 远层城市天际线
        skyline(g, 474, 811L, 60, 170, 0x161E44, 0x3A4A8E, 0x4FE0F0, 0xFF5AC8, 0xFF4060);
        radialGlow(g, 260, 474, 360, 44, 0x3A7AD8, 0.18, 4);
        radialGlow(g, 640, 470, 300, 40, 0xE04AB8, 0.16, 4);
        // 5) 近层低矮天际线（压住画面下沿，作为信号塔与高架轨道的底景）
        skyline(g, 528, 815L, 24, 70, 0x080C1E, 0x1E2A50, 0x4FE0F0, 0xFF5AC8, 0xFF4060);
        // 6) 中景霓虹信号塔 + 高架轨道（压在近层天际线之上）
        mast(g, 196, 508, 84, 0x0E1430, 0x2A3A6E, 0x4FE8FF);
        mast(g, 484, 512, 106, 0x0E1430, 0x2A3A6E, 0xFF5AC8);
        mast(g, 742, 506, 78, 0x0E1430, 0x2A3A6E, 0x4FE8FF);
        for (int x = 30; x < W; x += 132) {
            rect(g, x, 500, 8, 30, 0x0C1228);
            rectA(g, x, 500, 2, 30, 0x2A3A6E, 200);
            rect(g, x - 4, 498, 16, 4, 0x141C3C);
        }
        rect(g, 0, 490, W, 10, 0x0C1228);
        rect(g, 0, 490, W, 2, 0x2A3A6E);
        rect(g, 0, 488, W, 2, 0x4FE8FF);
        for (int x = 20; x < W; x += 90) {
            radialGlow(g, x, 489, 12, 8, 0x4FE8FF, 0.30, 2);
        }
        // 7) 地面霓虹雾
        radialGlow(g, 400, 524, 560, 28, 0xD84AB8, 0.16, 4);
    }

    /** 霓虹信号塔：细长塔身 + 横向桁架 + 顶部霓虹环与光晕。 */
    private static void mast(Graphics2D g, int cx, int baseY, int h, int bodyHex, int rimHex, int neonHex) {
        int topY = baseY - h;
        rect(g, cx - 3, topY, 6, h, bodyHex);
        rect(g, cx - 3, topY, 2, h, rimHex);
        for (int y = topY + 8; y < baseY; y += 16) {
            int half = 8 + (y - topY) * 8 / Math.max(1, h);
            rect(g, cx - half, y, half * 2, 2, bodyHex);
            rectA(g, cx - half, y, 2, 2, rimHex, 190);
            rectA(g, cx + half - 2, y, 2, 2, rimHex, 190);
        }
        // 顶部霓虹环 + 天线
        rect(g, cx - 2, topY - 12, 4, 12, rimHex);
        rect(g, cx - 8, topY - 2, 16, 4, neonHex);
        rect(g, cx - 6, topY - 6, 12, 2, mixHex(neonHex, 0xFFFFFF, 0.45));
        rect(g, cx - 2, topY - 16, 4, 4, 0xFF4060);
        radialGlow(g, cx, topY - 4, 26, 20, neonHex, 0.36, 2);
        radialGlow(g, cx, topY - 8, 14, 12, 0xFF4060, 0.24, 2);
    }

    @Override
    public void paintAir(Graphics2D g, long frame) {
        double t = time(frame);
        fireflies(g, t + 2.2, 16, 821L, 40, 760, 300, 520, 0x4FE8FF, 0xE8FFFF, 1);
        fireflies(g, t + 1.1, 8, 823L, 80, 720, 340, 520, 0xFF5AC8, 0xFFD8F0, 1);
        petals(g, t + 1.4, 10, 825L, new int[]{0x8FF2FF, 0xFF9AE0, 0xFFFFFF}, 0, W, 200, 500);
    }

    @Override
    protected void buildForeground(List<Strip> out) {
        out.add(strip(0, 500, 112, 100, 1.8, 0.4, g -> grassBlades(g, -4, 108, H, 26, 72, 381L,
                1.8, 0x04060F, 0x0C1428, 0x1E3A5A, false)));
        out.add(strip(690, 500, 110, 100, 1.8, 2.0, g -> grassBlades(g, 684, 804, H, 24, 68, 383L,
                1.8, 0x04060F, 0x0C1428, 0x1E3A5A, false)));
        out.add(strip(0, 566, 800, 34, 1.8, 3.4, g -> grassBlades(g, 0, 800, H, 6, 16, 387L,
                1.8, 0x080C1C, 0x141E3C, 0x2A4670, false)));
    }
}
