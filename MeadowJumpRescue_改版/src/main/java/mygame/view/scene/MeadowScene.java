package mygame.view.scene;

import static mygame.view.scene.SceneArt.*;

import java.awt.Graphics2D;
import java.util.List;

/**
 * 主题 1 · 暮光草甸（关卡模式第 1 关「草坪启程」）。
 *
 * <p>深靛夜空 → 紫 → 玫红 → 暖橙晚霞；大月亮 + 三层紫调云 + 四层山脊与谷底暖雾；
 * 中景剪影地标为风车与亮灯小屋，近景暗丘与树丛把画面收拢；动效为萤火虫与飘落花瓣。</p>
 */
public final class MeadowScene extends SceneTheme {

    private static final int[] GRASS = {0xB9E67C, 0x7FCB6E, 0x4E9F66, 0x2E7057};
    private static final int[] DIRT = {0xA8745E, 0x80554E, 0x5E3B3F, 0x3E262E};

    public MeadowScene() {
        super("meadow", "暮光草甸");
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
        return 5L;
    }

    @Override
    protected void paintBackdrop(Graphics2D g) {
        // 1) 天空：深靛 → 紫 → 玫红 → 暖橙（地平线晚霞）
        sky(g, new int[]{0x0A0D2C, 0x1B1B52, 0x3B2A70, 0x7A3D7C, 0xC25E78, 0xEE8E66, 0xFFC078},
                new double[]{0, 0.26, 0.50, 0.68, 0.82, 0.92, 1.0}, GROUND);
        // 2) 星河 + 星点
        milkyWay(g, 21L, 40, 60, 470, 250, 46, 0x9E8FE0, 420);
        stars(g, 31L, 150, 380, new int[]{0x7E8FC8, 0xAEB8E8, 0xE8ECFF, 0xFFF3D8}, 592, 118, 86);
        sparkle(g, 128, 58, 3, 0xCFE0FF);
        sparkle(g, 318, 96, 2, 0xFFF3D8);
        sparkle(g, 452, 44, 2, 0xCFE0FF);
        sparkle(g, 80, 190, 2, 0xE8ECFF);
        // 3) 月亮
        moon(g, 592, 118, 36, 0xFFF4D2, 0xE4CFA0, 0xFFFDF0, 0xCFE0FF);

        // 4) 云层（远层偏紫、近层偏暖；月光描边）
        g.drawImage(cloud(188, 56, 5L, 0x6A4C92, 0x463674, 0x2E2658, 0xB893C8), 54, 122, null);
        g.drawImage(cloud(128, 42, 9L, 0x74488A, 0x4E3474, 0x35275A, 0xD690B4), 372, 182, null);
        g.drawImage(cloud(238, 48, 13L, 0x8C4E82, 0x5E3A78, 0x40306A, 0xF2A48E), 588, 262, null);
        g.drawImage(cloud(330, 40, 17L, 0xC46C7E, 0x8E4C7E, 0x5E3A74, 0xFFCC94), 20, 370, null);
        g.drawImage(cloud(128, 42, 9L, 0x74488A, 0x4E3474, 0x35275A, 0xD690B4), 684, 402, null);

        // 5) 远山（带雾感紫）→ 暖雾带 → 中山（紫褐）
        mountains(g, 452, 96, 101L, 0x74518C, 0xC987A8, 0, 0, false, 1.0);
        radialGlow(g, 250, 452, 330, 42, 0xF2A089, 0.26, 4);
        radialGlow(g, 650, 446, 300, 36, 0xE88A9A, 0.20, 4);
        mountains(g, 484, 78, 202L, 0x3F3268, 0x8E6CA8, 0, 0, false, 1.0);
        // 中山山脊上的松树群
        int[] pineXs = {36, 96, 210, 258, 396, 430, 540, 706, 752};
        int[] pineHs = {34, 46, 30, 40, 36, 28, 44, 32, 38};
        for (int i = 0; i < pineXs.length; i++) {
            int pb = 462 + (i * 13) % 16;
            pine(g, pineXs[i], pb, pineHs[i], 0x2E2856, 0x7A5E9E, 0);
        }
        radialGlow(g, 420, 500, 520, 46, 0xFFB080, 0.22, 4);

        // 6) 近山剪影 + 地标（风车 + 小屋）与树丛
        mountains(g, 522, 52, 303L, 0x1E1B44, 0x4A3F7E, 0, 0, false, 1.0);
        windmill(g, 146, 500, 128, 0x191838, 0x5B4C8E, 0xFFC46A);
        cabin(g, 664, 514, 46, 26, 0x1B1A3E, 0x4C417E, 0xFFC46A);
        tree(g, 258, 514, 76, 0x181736, 0x5A4A8A, 0x8E6CA8);
        tree(g, 764, 520, 112, 0x161534, 0x50447E, 0x7C5E9E);
        tree(g, 40, 520, 72, 0x161534, 0x50447E, 0x7C5E9E);

        // 7) 低空暖雾（地平线暖色反光）
        radialGlow(g, 400, 524, 560, 30, 0xFFB07A, 0.24, 4);
    }

    @Override
    public void paintAir(Graphics2D g, long frame) {
        double t = time(frame);
        fireflies(g, t + 2.2, 16, 77L, 40, 760, 380, 528, 0xFFC860, 0xFFF4B0, 1);
        petals(g, t + 1.2, 16, 91L, new int[]{0xFFC0A8, 0xF7A8B8, 0xFFE0B0}, 0, W, 240, 520);
    }

    @Override
    protected void buildForeground(List<Strip> out) {
        out.add(strip(0, 490, 112, 110, 2.0, 0.0, g -> grassBlades(g, -4, 108, H, 34, 92, 41L,
                1.0, 0x0E0D24, 0x1E1B3C, 0x3C3360, false)));
        out.add(strip(684, 490, 116, 110, 2.0, 1.7, g -> grassBlades(g, 684, 804, H, 30, 84, 43L,
                1.0, 0x0E0D24, 0x1E1B3C, 0x3C3360, false)));
        out.add(strip(0, 566, 800, 34, 2.0, 3.1, g -> grassBlades(g, 0, 800, H, 6, 18, 47L,
                1.0, 0x1A1836, 0x2A3A5C, 0x3E5478, false)));
    }
}
