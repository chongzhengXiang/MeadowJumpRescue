package mygame.view.scene;

import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.image.BufferedImage;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import mygame.view.scene.SceneArt.GroundDecor;

/**
 * 场景主题（视图层）：一套主题 = 静态背景（天空 / 天体 / 云 / 山脊 / 地标）+ 主题地面与平台配色
 * + 每帧动态粒子 + 前景条 + 暗角。
 *
 * <p>只影响画面，不参与任何玩法逻辑：主题由 {@link Scenes} 根据当前快照决定
 * （关卡模式按关号固定，其他模式按每局随机种子选取）。静态背景与前景条在首次使用时
 * 离屏预渲染并缓存，每帧只做贴图与少量粒子矩形；地面与平台按关卡平台布局另缓存，
 * 由 {@link Scenes} 负责拼接。</p>
 */
public abstract class SceneTheme {

    /** 前景条：缓存好的一张局部图 + 左上角偏移 + 微幅摆动参数（振幅 px、相位）。 */
    public record Strip(BufferedImage image, int x, int y, double swayAmp, double phase) {
    }

    private final String id;
    private final String name;
    private BufferedImage backdrop;
    private List<Strip> strips;

    protected SceneTheme(String id, String name) {
        if (id == null || id.isBlank() || name == null || name.isBlank()) {
            throw new IllegalArgumentException("scene id/name must not be blank");
        }
        this.id = id;
        this.name = name;
    }

    /** 主题标识（存档 / 测试用，稳定且唯一）。 */
    public final String id() {
        return id;
    }

    /** 主题显示名（如「暮光草甸」）。 */
    public final String name() {
        return name;
    }

    /** 地面表层 4 色：高光 / 主色 / 暗部 / 底缘。 */
    public abstract int[] grassColors();

    /** 土层 4 色：高光 / 主色 / 暗部 / 底缘。 */
    public abstract int[] dirtColors();

    /** 地面表层装饰样式。 */
    public GroundDecor groundDecor() {
        return SceneArt.GroundDecor.FLOWERS;
    }

    /** 平台底部是否垂挂发光冰锥 / 熔岩滴（否则垂挂藤根）。 */
    public boolean crystalPlatforms() {
        return false;
    }

    /** 冰锥 / 熔岩滴的强调色（{@link #crystalPlatforms()} 为 true 时有效）。 */
    public int accentColor() {
        return 0;
    }

    /** 地面与平台随机细节的种子。 */
    public long terrainSeed() {
        return id.hashCode();
    }

    /** 绘制静态背景（800×600 画布坐标；实际只取 0..540 区域，山体等越过 540 的部分会被裁掉）。 */
    protected abstract void paintBackdrop(Graphics2D g);

    /** 每帧空中动效（萤火、飘雪、花瓣、余烬），{@code frame} 为快照帧号。 */
    public abstract void paintAir(Graphics2D g, long frame);

    /** 构建前景条（草叶、角落枝叶、雪堆等），首次使用时调用一次。 */
    protected abstract void buildForeground(List<Strip> out);

    /** 懒加载静态背景（800×540）。 */
    public final synchronized BufferedImage backdropImage() {
        if (backdrop == null) {
            BufferedImage im = new BufferedImage(SceneArt.W, SceneArt.GROUND, BufferedImage.TYPE_INT_ARGB);
            Graphics2D g = im.createGraphics();
            try {
                g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_OFF);
                g.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_OFF);
                paintBackdrop(g);
            } finally {
                g.dispose();
            }
            backdrop = im;
        }
        return backdrop;
    }

    /** 懒加载前景条。 */
    public final synchronized List<Strip> foregroundStrips() {
        if (strips == null) {
            List<Strip> out = new ArrayList<>();
            buildForeground(out);
            strips = Collections.unmodifiableList(out);
        }
        return strips;
    }
}
