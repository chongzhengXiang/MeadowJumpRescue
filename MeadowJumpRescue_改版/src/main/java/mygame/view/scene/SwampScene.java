package mygame.view.scene;

import static mygame.view.scene.SceneArt.*;

import java.awt.Graphics2D;
import java.util.List;

/**
 * 主题 4 · 萤沼秘境（关卡模式第 3 关「黏黏草地」）。
 *
 * <p>墨绿夜空 → 沼泽青绿地平线，淡绿月亮；枯树与芦苇剪影沿山脊排开，谷底浮着荧光绿雾，
 * 中景地标为一大一小两丛发光蘑菇；地面是苔绿色草皮配荧光小蘑菇，平台垂挂藤根；
 * 动效为黄绿萤火与漂浮孢子。</p>
 */
public final class SwampScene extends SceneTheme {

    private static final int[] GRASS = {0x9FE08A, 0x5FBE78, 0x358A64, 0x1F5A4E};
    private static final int[] DIRT = {0x5A6A4E, 0x3E4E40, 0x2A3632, 0x1A2424};

    public SwampScene() {
        super("swamp", "萤沼秘境");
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
        return GroundDecor.MUSHROOMS;
    }

    @Override
    public long terrainSeed() {
        return 33L;
    }

    @Override
    protected void paintBackdrop(Graphics2D g) {
        // 1) 天空：墨绿 → 沼泽绿 → 灰绿亮带
        sky(g, new int[]{0x031412, 0x06211C, 0x0C352A, 0x184C3C, 0x2C6A50, 0x5C8E62},
                new double[]{0, 0.26, 0.50, 0.70, 0.86, 1.0}, GROUND);
        // 2) 稀疏星点 + 淡绿月亮
        stars(g, 401L, 90, 320, new int[]{0x6E9A9A, 0x9EC8B8, 0xD8F0D8}, 648, 104, 76);
        sparkle(g, 140, 66, 2, 0xC8F0D8);
        sparkle(g, 360, 108, 3, 0xE0FFE8);
        sparkle(g, 500, 52, 2, 0xB8E8CC);
        moon(g, 648, 104, 26, 0xDCF2D2, 0xA8CC9C, 0xF4FFF0, 0x9EDCB0);
        // 3) 低云（墨绿偏灰）
        g.drawImage(cloud(220, 56, 411L, 0x2E5A50, 0x1E403C, 0x14302E, 0x6EA88A), 60, 150, null);
        g.drawImage(cloud(160, 44, 415L, 0x3A6A58, 0x264A44, 0x163634, 0x8EBE98), 410, 110, null);
        g.drawImage(cloud(280, 50, 419L, 0x3E6E58, 0x284E46, 0x183A34, 0x9CCAA0), 520, 300, null);
        g.drawImage(cloud(180, 44, 423L, 0x2E5A50, 0x1E403C, 0x14302E, 0x6EA88A), 0, 360, null);
        // 4) 远山（雾青绿）
        mountains(g, 456, 64, 421L, 0x2E4C44, 0x5E8A6C, 0, 0, false, 1.0);
        radialGlow(g, 250, 458, 340, 42, 0x5FB080, 0.22, 4);
        radialGlow(g, 640, 452, 300, 36, 0x8FD090, 0.16, 4);
        // 5) 中山 + 枯树与芦苇剪影
        mountains(g, 486, 54, 422L, 0x1B3A32, 0x3E6E58, 0, 0, false, 1.0);
        deadTree(g, 96, 492, 58, 0x122A26, 0x3A6E5C, 811L);
        deadTree(g, 228, 494, 46, 0x122A26, 0x3A6E5C, 813L);
        deadTree(g, 566, 492, 62, 0x122A26, 0x3A6E5C, 815L);
        deadTree(g, 712, 490, 50, 0x122A26, 0x3A6E5C, 817L);
        grassBlades(g, 0, W, 494, 6, 18, 425L, 1.0, 0x16342E, 0x2A5444, 0x44806A, false);
        // 谷底荧光绿雾
        radialGlow(g, 400, 494, 520, 38, 0x6FCF9A, 0.20, 4);
        // 6) 近山暗脊 + 地标：发光蘑菇丛与近景枯树
        mountains(g, 524, 40, 423L, 0x0E2622, 0x2A5446, 0, 0, false, 1.0);
        deadTree(g, 60, 524, 84, 0x0C221E, 0x2E5E50, 821L);
        mushrooms(g, 748, 522, 2, 831L, 0x16382E, 0x2AA888, 0x7FF0C8, 0x4FE0B0);
        mushrooms(g, 118, 520, 1, 833L, 0x16382E, 0x2AA888, 0x8EF2CC, 0x4FE0B0);
        // 7) 低空绿雾
        radialGlow(g, 400, 524, 560, 28, 0x6FCF9A, 0.18, 4);
    }

    @Override
    public void paintAir(Graphics2D g, long frame) {
        double t = time(frame);
        fireflies(g, t + 2.2, 24, 177L, 30, 770, 330, 528, 0xB8FF6A, 0xF4FFC8, 1);
        petals(g, t + 1.3, 14, 193L, new int[]{0xA8F0C8, 0xD8FFE0, 0x8FE8D0}, 0, W, 220, 520);
    }

    @Override
    protected void buildForeground(List<Strip> out) {
        out.add(strip(0, 500, 112, 100, 1.6, 0.5, g -> {
            grassBlades(g, -4, 108, H, 30, 86, 311L, 1.6, 0x08201E, 0x123C36, 0x246457, false);
            mushrooms(g, 52, 602, 1, 841L, 0x14332C, 0x2AA888, 0x8EF2CC, 0x4FE0B0);
        }));
        out.add(strip(690, 500, 110, 100, 1.6, 2.1, g -> {
            grassBlades(g, 684, 804, H, 28, 82, 313L, 1.6, 0x08201E, 0x123C36, 0x246457, false);
            mushrooms(g, 748, 602, 1, 843L, 0x14332C, 0x2AA888, 0x8EF2CC, 0x4FE0B0);
        }));
        out.add(strip(0, 566, 800, 34, 1.6, 3.5, g -> grassBlades(g, 0, 800, H, 6, 18, 317L,
                1.6, 0x0C2622, 0x18443A, 0x2C6A58, false)));
    }
}
