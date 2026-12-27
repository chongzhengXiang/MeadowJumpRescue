package mygame.view.scene;

import static mygame.view.scene.SceneArt.*;

import java.awt.Graphics2D;
import java.util.List;

/**
 * 主题 2 · 星夜幻境（关卡模式第 2 关「夜空蝠影」）。
 *
 * <p>近黑靛蓝 → 深紫 → 品红地平线，品红与青色星云对角呼应；带环行星、两颗流星、
 * 两座浮空水晶岛与带青色符文的遗迹拱门；地面是荧光青色草皮，平台为水晶材质并垂挂冰晶；
 * 动效为荧光孢子与星尘。</p>
 */
public final class StarlitScene extends SceneTheme {

    private static final int[] GRASS = {0xB8FFF0, 0x56E2C4, 0x2BA7AC, 0x16687E};
    private static final int[] DIRT = {0x4E52A2, 0x353A84, 0x252B6A, 0x171C4E};

    public StarlitScene() {
        super("starlit", "星夜幻境");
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
    public boolean crystalPlatforms() {
        return true;
    }

    @Override
    public int accentColor() {
        return 0x8FF2FF;
    }

    @Override
    public long terrainSeed() {
        return 17L;
    }

    @Override
    protected void paintBackdrop(Graphics2D g) {
        // 1) 天空：近黑靛蓝 → 深紫 → 品红地平线
        sky(g, new int[]{0x05061E, 0x0D0D3C, 0x1E155C, 0x3C237E, 0x632F96, 0x8A3FA2, 0xA652A8},
                new double[]{0, 0.24, 0.48, 0.70, 0.86, 0.95, 1.0}, GROUND);
        // 2) 星云：品红 + 青色大块柔光 + 细碎星尘
        radialGlow(g, 170, 190, 230, 170, 0xB24BC8, 0.24, 4);
        radialGlow(g, 120, 230, 130, 100, 0xE06AD0, 0.12, 4);
        radialGlow(g, 600, 300, 220, 150, 0x2FA8D8, 0.18, 4);
        radialGlow(g, 690, 200, 120, 90, 0x4FC8E8, 0.10, 4);
        milkyWay(g, 51L, 40, 300, 360, 80, 52, 0xB09AE8, 520);
        stars(g, 61L, 230, 470, new int[]{0x7E86E0, 0xA8B0FF, 0xE8ECFF, 0xFFD8F4}, 622, 126, 96);
        sparkle(g, 96, 72, 3, 0xD8E0FF);
        sparkle(g, 236, 48, 2, 0xFFE0F8);
        sparkle(g, 330, 150, 3, 0xBFF0FF);
        sparkle(g, 470, 84, 2, 0xE8ECFF);
        sparkle(g, 720, 300, 2, 0xBFF0FF);
        sparkle(g, 60, 250, 2, 0xFFE0F8);
        // 3) 流星
        shootingStar(g, 300, 132, 96, 26, 0xFFF0D8);
        shootingStar(g, 736, 78, 54, 34, 0xCFF0FF);
        // 4) 带环行星 + 小卫星
        planet(g, 622, 126, 42);
        radialGlow(g, 516, 190, 14, 14, 0xC8B8FF, 0.25, 2);
        rect(g, 512, 186, 8, 8, 0xCFC4FF);
        rect(g, 514, 186, 4, 2, 0xF4F0FF);
        // 5) 远层尖峰山脉（紫蓝，带冷色棱线）
        mountains(g, 470, 150, 501L, 0x372A78, 0x7C66D0, 0, 0, true, 1.0);
        radialGlow(g, 260, 468, 360, 46, 0x9A5AD0, 0.20, 4);
        radialGlow(g, 640, 464, 300, 40, 0x3F9AD8, 0.16, 4);
        // 中景浮空岛两座
        floatingIsland(g, 150, 428, 150, 62, 0x2A2268, 0x8A78E0, 0x5A4AB8, 0x4FE0F0, 71L);
        floatingIsland(g, 690, 392, 110, 48, 0x261F60, 0x7C6AD8, 0x4E40AC, 0x4FE0F0, 77L);
        // 6) 中山脊（带水晶簇与遗迹拱门）
        mountains(g, 512, 72, 502L, 0x1B1650, 0x4E44B0, 0, 0, false, 1.0);
        crystals(g, 350, 512, 1, 91L, 0x1A1550, 0x6A5AD0, 0x5FE0F0);
        crystals(g, 540, 512, 1, 93L, 0x1A1550, 0x6A5AD0, 0x5FE0F0);
        ruinArch(g, 566, 514, 74, 0x161244, 0x4A40A8, 0x6FE8F8);
        // 7) 近层暗脊 + 零星荧光草
        mountains(g, 528, 42, 503L, 0x100E36, 0x35308A, 0, 0, false, 1.0);
        java.util.Random gr = new java.util.Random(1234);
        for (int i = 0; i < 26; i++) {
            int gx = gr.nextInt(W / 2) * 2;
            int gy = 506 + gr.nextInt(12) * 2;
            rect(g, gx, gy, 2, 4, mixHex(0x100E36, 0x4FE0C8, 0.35 + gr.nextDouble() * 0.4));
        }
        radialGlow(g, 400, 524, 520, 26, 0x7A4FD0, 0.20, 4);
    }

    @Override
    public void paintAir(Graphics2D g, long frame) {
        double t = time(frame);
        fireflies(g, t + 2.4, 22, 177L, 40, 760, 340, 528, 0x4FE0FF, 0xE8FFFF, 1);
        petals(g, t + 1.4, 20, 191L, new int[]{0x9FF0FF, 0xD8C8FF, 0xFFFFFF}, 0, W, 180, 520);
    }

    @Override
    protected void buildForeground(List<Strip> out) {
        out.add(strip(0, 480, 110, 120, 2.0, 0.4, g -> {
            crystals(g, 24, 606, 2, 301L, 0x0E0C2E, 0x38327E, 0x5FE0FF);
            grassBlades(g, -4, 110, H, 34, 92, 141L, 1.8, 0x0A0A28, 0x16305C, 0x2F6E9C, false);
        }));
        out.add(strip(690, 480, 110, 120, 2.0, 2.0, g -> {
            crystals(g, 776, 606, 2, 303L, 0x0E0C2E, 0x38327E, 0x5FE0FF);
            grassBlades(g, 684, 804, H, 30, 86, 143L, 1.8, 0x0A0A28, 0x16305C, 0x2F6E9C, false);
        }));
        out.add(strip(0, 566, 800, 34, 2.0, 3.4, g -> grassBlades(g, 0, 800, H, 6, 18, 147L,
                1.8, 0x121240, 0x1C4A6E, 0x3A86A8, false)));
    }
}
