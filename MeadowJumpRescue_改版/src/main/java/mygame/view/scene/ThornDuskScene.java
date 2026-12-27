package mygame.view.scene;

import static mygame.view.scene.SceneArt.*;

import java.awt.Graphics2D;
import java.util.List;

/**
 * 主题 5 · 赤暮荆棘（关卡模式第 4 关「荆棘通道」）。
 *
 * <p>暗紫红夜空 → 绛红 → 橙红地平线，一轮带横纹的巨大落日压在山脊后；远山为尖锐赤峰，
 * 中景与近景遍布枯树荆棘剪影（右侧一株大荆棘树为地标），右上有残枝框景；
 * 地面为枯黄偏红的干草地，平台垂挂深色藤根；动效为上升余烬与少量橙色流萤。</p>
 */
public final class ThornDuskScene extends SceneTheme {

    private static final int[] GRASS = {0xD89A6A, 0xA85C48, 0x74343A, 0x4A202C};
    private static final int[] DIRT = {0x6A4440, 0x4A2E32, 0x301E26, 0x1E1018};

    public ThornDuskScene() {
        super("thorn-dusk", "赤暮荆棘");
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
        return GroundDecor.NONE;
    }

    @Override
    public long terrainSeed() {
        return 47L;
    }

    @Override
    protected void paintBackdrop(Graphics2D g) {
        // 1) 天空：暗紫 → 绛红 → 橙红地平线
        sky(g, new int[]{0x180A16, 0x38122A, 0x6A1E34, 0xA2363A, 0xD25C34, 0xF0923E},
                new double[]{0, 0.24, 0.48, 0.68, 0.86, 1.0}, GROUND);
        // 2) 稀疏暖色星点
        stars(g, 501L, 70, 300, new int[]{0xC88A9A, 0xE8B0A0, 0xFFE0C0}, 0, 0, 0);
        sparkle(g, 120, 60, 2, 0xFFD8B8);
        sparkle(g, 430, 90, 3, 0xFFE8C8);
        sparkle(g, 620, 52, 2, 0xFFD0A8);
        // 3) 落日（下半会被远山挡住）
        sun(g, 248, 466, 78, 0xFFE0A0, 0xFF9A4A, 0xFFF0C8, 0xFFB060);
        // 4) 暮云（绛紫 → 橙粉）
        g.drawImage(cloud(220, 54, 511L, 0x7A2E44, 0x4E1C36, 0x34122A, 0xC86A5A), 70, 140, null);
        g.drawImage(cloud(150, 42, 513L, 0x8A3444, 0x5A2038, 0x3A142A, 0xE08A5A), 440, 108, null);
        g.drawImage(cloud(270, 50, 517L, 0xB04A4A, 0x7A2E3E, 0x4E1C30, 0xF4A468), 520, 268, null);
        g.drawImage(cloud(340, 42, 519L, 0xC85A48, 0x8A3440, 0x5A2030, 0xFFC080), 10, 382, null);
        // 5) 远层尖峰山（赤褐）
        mountains(g, 468, 136, 521L, 0x6E283E, 0xC06A58, 0, 0, true, 1.0);
        radialGlow(g, 250, 468, 360, 44, 0xE88A4A, 0.22, 4);
        radialGlow(g, 640, 464, 300, 40, 0xE06A4A, 0.16, 4);
        // 6) 中山 + 枯树
        mountains(g, 498, 74, 522L, 0x3E182C, 0x8A3E48, 0, 0, false, 1.0);
        deadTree(g, 130, 502, 66, 0x2A1020, 0x7A3442, 531L);
        deadTree(g, 656, 500, 58, 0x2A1020, 0x7A3442, 533L);
        deadTree(g, 420, 498, 44, 0x2A1020, 0x6A2E3C, 535L);
        radialGlow(g, 420, 500, 520, 40, 0xF08A4A, 0.18, 4);
        // 7) 近山暗脊 + 大荆棘树地标
        mountains(g, 526, 48, 523L, 0x240E1E, 0x522033, 0, 0, false, 1.0);
        deadTree(g, 700, 524, 108, 0x1A0A16, 0x6A2A3C, 541L);
        deadTree(g, 84, 524, 78, 0x1A0A16, 0x5A2434, 543L);
        deadTree(g, 568, 522, 54, 0x1A0A16, 0x5A2434, 545L);
        // 8) 低空余晖
        radialGlow(g, 400, 524, 540, 28, 0xF08A4A, 0.20, 4);
    }

    @Override
    public void paintAir(Graphics2D g, long frame) {
        double t = time(frame);
        embers(g, t + 1.0, 26, 511L, 0, W, 330, 560, 0xFFE0A0, 0xFF7A3A);
        fireflies(g, t + 2.6, 10, 515L, 80, 720, 360, 520, 0xFFB060, 0xFFF0C0, 1);
    }

    @Override
    protected void buildForeground(List<Strip> out) {
        out.add(strip(0, 480, 110, 120, 1.7, 0.7, g -> grassBlades(g, -4, 108, H, 30, 88, 351L,
                1.7, 0x120812, 0x2A1222, 0x5A2436, false)));
        out.add(strip(650, 0, 150, 140, 0.0, 0.0, g -> foregroundBranch(g, 800, 0, true,
                0x120812, 0x2A1222, 0x8A3A48)));
        out.add(strip(684, 500, 116, 100, 1.7, 2.3, g -> grassBlades(g, 684, 804, H, 28, 82, 353L,
                1.7, 0x120812, 0x2A1222, 0x5A2436, false)));
        out.add(strip(0, 566, 800, 34, 1.7, 3.7, g -> grassBlades(g, 0, 800, H, 6, 18, 357L,
                1.7, 0x1A0C16, 0x2E1626, 0x4A2438, false)));
    }
}
