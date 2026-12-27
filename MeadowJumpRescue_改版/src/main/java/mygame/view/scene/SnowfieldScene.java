package mygame.view.scene;

import static mygame.view.scene.SceneArt.*;

import java.awt.Graphics2D;
import java.util.List;

/**
 * 主题 3 · 雪原极光（随机场景池）。
 *
 * <p>极夜深蓝 → 冰青地平线；两层绿青主极光帘幕 + 一层紫粉副帘；带积雪受光面的尖峰雪山、
 * 压雪松林，右下角亮灯小屋（炊烟 + 雪地反光）是冷色世界里唯一的暖色焦点；
 * 地面为积雪与冰层，平台垂挂冰锥；动效为三层飘雪。</p>
 */
public final class SnowfieldScene extends SceneTheme {

    private static final int[] SNOW = {0xFFFFFF, 0xE2F0FF, 0xACC9EA, 0x7C9FCB};
    private static final int[] ICE = {0x7E9CC4, 0x607DA8, 0x48628C, 0x32496E};

    public SnowfieldScene() {
        super("snowfield", "雪原极光");
    }

    @Override
    public int[] grassColors() {
        return SNOW.clone();
    }

    @Override
    public int[] dirtColors() {
        return ICE.clone();
    }

    @Override
    public GroundDecor groundDecor() {
        return GroundDecor.SNOW;
    }

    @Override
    public boolean crystalPlatforms() {
        return true;
    }

    @Override
    public int accentColor() {
        return 0xBFF0FF;
    }

    @Override
    public long terrainSeed() {
        return 27L;
    }

    @Override
    protected void paintBackdrop(Graphics2D g) {
        // 1) 天空：极夜深蓝 → 冰青地平线
        sky(g, new int[]{0x03102A, 0x061C3A, 0x0B3050, 0x114866, 0x1A6584, 0x2A88A0},
                new double[]{0, 0.30, 0.58, 0.80, 0.93, 1.0}, GROUND);
        // 2) 星空 + 小月亮
        stars(g, 71L, 120, 320, new int[]{0x7E94C8, 0xAEC4E8, 0xE8F2FF}, 692, 88, 64);
        sparkle(g, 150, 54, 2, 0xD8ECFF);
        sparkle(g, 420, 38, 3, 0xE8F6FF);
        sparkle(g, 560, 96, 2, 0xCFE8FF);
        moon(g, 694, 88, 22, 0xF4FAFF, 0xC8DCF0, 0xFFFFFF, 0xA8D4FF);
        // 3) 极光：主帘（绿→青，叠两层更饱满）+ 副帘（紫→粉）
        aurora(g, 200, 78, 0.0, 0x2A6AD8, 0x3FEAC8, 0xA8FFD0);
        aurora(g, 196, 64, 0.7, 0x2A7AD0, 0x5FF0D0, 0xC0FFE4);
        aurora(g, 132, 52, 1.9, 0x8A4AD8, 0xE070D8, 0xB090FF);
        // 4) 远层雪山（尖锐峰 + 积雪受光面）
        mountains(g, 470, 150, 601L, 0x3E5C90, 0x8EB2DC, 0xF4FBFF, 0x8FB4DE, true, 0.32);
        radialGlow(g, 280, 470, 360, 44, 0x7EC0E0, 0.20, 4);
        radialGlow(g, 640, 466, 300, 40, 0xB8E0F4, 0.16, 4);
        // 5) 中层雪丘 + 雪松
        mountains(g, 498, 78, 602L, 0x26426E, 0x6E96C8, 0xDCEBFA, 0x94B6DC, false, 0.42);
        int[] px = {42, 104, 168, 236, 316, 384, 468, 528, 604, 738, 782};
        int[] ph = {52, 42, 60, 38, 50, 64, 40, 54, 46, 58, 44};
        for (int i = 0; i < px.length; i++) {
            int pb = 496 + (i * 11) % 12;
            pine(g, px[i], pb, ph[i], 0x16304E, 0x5A82B4, 0xEAF4FF);
        }
        // 6) 近层暗丘 + 暖灯小屋
        mountains(g, 526, 48, 603L, 0x132A4C, 0x3E6296, 0xC8DEF4, 0x6E92C0, false, 0.50);
        cabin(g, 668, 522, 52, 30, 0x11243F, 0x3C5E90, 0xFFD27A);
        radialGlow(g, 672, 504, 46, 34, 0xFFC870, 0.26, 2);
        radialGlow(g, 672, 524, 56, 10, 0xFFC870, 0.20, 2);
        // 烟囱炊烟
        for (int i = 0; i < 5; i++) {
            radialGlow(g, 700 + i * 7, 476 - i * 10, 12 + i * 4, 10 + i * 3, 0xC8DCF0, 0.13, 2);
        }
        radialGlow(g, 400, 526, 520, 26, 0x9AD0E8, 0.18, 4);
    }

    @Override
    public void paintAir(Graphics2D g, long frame) {
        double t = time(frame);
        snow(g, t + 1.0, 150, 211L);
    }

    @Override
    protected void buildForeground(List<Strip> out) {
        out.add(strip(0, 498, 122, 102, 1.5, 0.3, g -> {
            snowDrift(g, 6, 210, 38, 0xFFFFFF, 0xE6F2FF, 0x9EC0E6);
            grassBlades(g, -4, 108, H, 30, 84, 241L, 1.5, 0x0A1E38, 0x16324E, 0x2E5878, true);
        }));
        out.add(strip(678, 498, 122, 102, 1.5, 1.9, g -> {
            snowDrift(g, 794, 210, 38, 0xFFFFFF, 0xE6F2FF, 0x9EC0E6);
            grassBlades(g, 686, 804, H, 28, 78, 243L, 1.5, 0x0A1E38, 0x16324E, 0x2E5878, true);
        }));
        out.add(strip(0, 566, 800, 34, 1.5, 3.3, g -> grassBlades(g, 0, 800, H, 6, 18, 247L,
                1.5, 0x142C4A, 0x24466A, 0x3C6A92, true)));
    }
}
