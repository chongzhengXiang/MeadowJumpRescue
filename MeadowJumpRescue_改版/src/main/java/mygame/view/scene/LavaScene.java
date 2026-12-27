package mygame.view.scene;

import static mygame.view.scene.SceneArt.*;

import java.awt.Graphics2D;
import java.util.List;

/**
 * 主题 6 · 熔岩终章（关卡模式第 5 关「终章冲刺」）。
 *
 * <p>烟尘黑 → 暗红 → 火橙 → 亮金地平线；两座喷发中的火山（火山口辉光、熔岩流、烟柱）
 * 与尖刺状玄武岩峰构成天际线，山脊间嵌着几处熔岩池；地面是焦黑岩层与余烬裂缝，
 * 平台垂挂熔岩滴；动效为上升余烬。</p>
 */
public final class LavaScene extends SceneTheme {

    private static final int[] GRASS = {0x8A4A3A, 0x5A2A26, 0x3A1A1E, 0x221014};
    private static final int[] DIRT = {0x2E1C20, 0x22141A, 0x170D12, 0x0E070C};

    public LavaScene() {
        super("lava", "熔岩终章");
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
        return GroundDecor.EMBERS;
    }

    @Override
    public boolean crystalPlatforms() {
        return true;
    }

    @Override
    public int accentColor() {
        return 0xFF8A2A;
    }

    @Override
    public long terrainSeed() {
        return 53L;
    }

    @Override
    protected void paintBackdrop(Graphics2D g) {
        // 1) 天空：烟尘黑 → 暗红 → 火橙 → 亮金
        sky(g, new int[]{0x120A10, 0x26101A, 0x4A1622, 0x7E221E, 0xC24A1E, 0xFF8A2A, 0xFFC24A},
                new double[]{0, 0.22, 0.45, 0.65, 0.82, 0.93, 1.0}, GROUND);
        // 2) 稀疏暗星
        stars(g, 601L, 40, 240, new int[]{0xC85A4A, 0xE88A5A, 0xFFD0A0}, 0, 0, 0);
        // 3) 火山烟云（暗红 + 火橙描边）
        g.drawImage(cloud(240, 56, 611L, 0x5A1E24, 0x3A121C, 0x240C14, 0xC2502A), 60, 130, null);
        g.drawImage(cloud(170, 44, 613L, 0x6A2426, 0x44161E, 0x2A0E16, 0xE87A3A), 430, 96, null);
        g.drawImage(cloud(300, 52, 617L, 0x8A2E26, 0x5A1C22, 0x38101A, 0xFFA050), 500, 270, null);
        g.drawImage(cloud(340, 44, 619L, 0xA83A28, 0x6E2224, 0x42141C, 0xFFC070), 0, 390, null);
        // 4) 两座火山（远）
        volcano(g, 190, 474, 260, 150, 0x3A141E, 0x8A2E22, 0xFF6A2A, 0xFFD24A, 621L);
        volcano(g, 630, 470, 200, 118, 0x34121C, 0x7A2820, 0xFF6A2A, 0xFFD24A, 623L);
        radialGlow(g, 400, 472, 420, 60, 0xFF6A2A, 0.26, 4);
        // 5) 远层尖刺玄武岩峰 + 山间熔岩池
        mountains(g, 478, 96, 631L, 0x3A1620, 0x8A3222, 0, 0, true, 1.0);
        lavaPool(g, 250, 486, 150, 10, 0xC23A1E, 0xFF7A2A, 0xFFD85A);
        lavaPool(g, 610, 490, 130, 9, 0xC23A1E, 0xFF7A2A, 0xFFD85A);
        // 6) 中山 + 熔岩河
        mountains(g, 500, 70, 632L, 0x26101A, 0x6A241C, 0, 0, false, 1.0);
        lavaPool(g, 400, 502, 220, 12, 0xC23A1E, 0xFF8A2A, 0xFFE070);
        // 7) 近山暗脊 + 近处熔岩池
        mountains(g, 526, 46, 633L, 0x180A12, 0x4A1A1E, 0, 0, false, 1.0);
        lavaPool(g, 520, 524, 180, 12, 0xB8341E, 0xFF8A2A, 0xFFE070);
        // 8) 低空火光
        radialGlow(g, 400, 524, 560, 28, 0xFF7A2A, 0.22, 4);
    }

    @Override
    public void paintAir(Graphics2D g, long frame) {
        double t = time(frame);
        embers(g, t + 0.6, 30, 631L, 0, W, 280, 560, 0xFFE0A0, 0xFF7A3A);
    }

    @Override
    protected void buildForeground(List<Strip> out) {
        out.add(strip(0, 500, 112, 100, 1.8, 0.2, g -> grassBlades(g, -4, 108, H, 26, 78, 361L,
                1.8, 0x120710, 0x2A0E18, 0x5A2222, false)));
        out.add(strip(690, 500, 110, 100, 1.8, 2.2, g -> grassBlades(g, 684, 804, H, 24, 74, 363L,
                1.8, 0x120710, 0x2A0E18, 0x5A2222, false)));
        out.add(strip(0, 566, 800, 34, 1.8, 3.6, g -> grassBlades(g, 0, 800, H, 6, 18, 367L,
                1.8, 0x1C0C12, 0x3A161C, 0x7A2A20, false)));
    }
}
