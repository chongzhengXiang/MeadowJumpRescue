package mygame.view.scene;

import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.image.BufferedImage;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import mygame.controller.FrameSnapshot;
import mygame.model.GameConfig;
import mygame.model.GameMode;
import mygame.model.LevelCatalog;

/**
 * 场景主题注册表与绘制入口（视图层）。
 *
 * <p><b>选场景规则</b>：关卡模式按关号固定（第 1~5 关依次为暮光草甸、星夜幻境、萤沼秘境、
 * 赤暮荆棘、熔岩终章）；其他模式每局从全部 8 个主题里随机抽一个——随机数在
 * {@code GameController} 构造时抽好并随快照发布（{@link FrameSnapshot#sceneSeed()}），
 * 因此同一局里所有帧、暂停浮层与结算页用的是同一个场景，重开一局才重新抽。</p>
 *
 * <p>绘制分三层：静态底图（背景 + 地面 + 平台，按「主题 + 平台布局」离屏缓存，LRU 保留最近 6 张）、
 * 空中粒子（每帧按帧号计算）、前景条与暗角。只影响画面，不触碰物理、碰撞与存档。</p>
 */
public final class Scenes {

    /** 关卡模式固定场景的关数（第 1~5 关依次对应 {@link #all()} 的前 5 个主题）。 */
    public static final int LEVEL_STAGE_COUNT = LevelCatalog.STAGE_COUNT;

    private static final List<SceneTheme> ALL = List.of(
            new MeadowScene(),
            new StarlitScene(),
            new SwampScene(),
            new ThornDuskScene(),
            new LavaScene(),
            new SnowfieldScene(),
            new LanternScene(),
            new MechCityScene());

    private static final int TERRAIN_CACHE_MAX = 8;
    private static final Map<Long, BufferedImage> TERRAIN_CACHE =
            new LinkedHashMap<>(16, 0.75f, true) {
                @Override
                protected boolean removeEldestEntry(Map.Entry<Long, BufferedImage> eldest) {
                    return size() > TERRAIN_CACHE_MAX;
                }
            };

    private static BufferedImage vignette;

    private Scenes() {
        throw new AssertionError("Scenes is a utility class");
    }

    /** 全部场景主题（顺序固定：前 5 个依次对应第 1~5 关）。 */
    public static List<SceneTheme> all() {
        return ALL;
    }

    /** 主题在注册表中的序号（找不到返回 -1）。 */
    public static int indexOf(SceneTheme theme) {
        return ALL.indexOf(theme);
    }

    /** 按主题 id 取主题（例如 "starlit"）；找不到时退回第一个主题。 */
    public static SceneTheme byId(String id) {
        if (id != null) {
            for (SceneTheme t : ALL) {
                if (t.id().equals(id)) {
                    return t;
                }
            }
        }
        return ALL.get(0);
    }

    /**
     * 关卡模式的固定场景：第 1~5 关依次为暮光草甸、星夜幻境、萤沼秘境、赤暮荆棘、熔岩终章；
     * 越界关号按取模兜底（不会抛异常，防止绘制线程被坏数据打断）。
     */
    public static SceneTheme forStage(int stageNumber) {
        if (stageNumber >= 1 && stageNumber <= LEVEL_STAGE_COUNT) {
            return ALL.get(stageNumber - 1);
        }
        return ALL.get(Math.floorMod(stageNumber, ALL.size()));
    }

    /** 非关卡模式的随机场景：同一 {@code sceneSeed} 恒等映射到同一主题。 */
    public static SceneTheme forRun(int sceneSeed) {
        return ALL.get(Math.floorMod(sceneSeed, ALL.size()));
    }

    /** 按快照取本帧应该画的场景主题。 */
    public static SceneTheme forSnapshot(FrameSnapshot snap) {
        if (snap == null) {
            return ALL.get(0);
        }
        if (snap.mode() == GameMode.LEVELS) {
            return forStage(snap.stageNumber());
        }
        return forRun(snap.sceneSeed());
    }

    /** 快照对应的平台布局 id（关卡按关卡表，其他模式按模式默认布局），非法时退回布局 1。 */
    public static int layoutOf(FrameSnapshot snap) {
        try {
            if (snap != null && snap.mode() == GameMode.LEVELS) {
                return LevelCatalog.stage(snap.stageNumber()).layoutId();
            }
            if (snap != null && snap.mode() != null) {
                return snap.mode().layoutId();
            }
        } catch (RuntimeException e) {
            // 快照数据不完整时退回默认布局
        }
        return 1;
    }

    /** 画静态底图：主题背景 + 该布局下的地面与平台（各自缓存，只做贴图）。 */
    public static void paintBase(Graphics2D g, SceneTheme theme, int layoutId) {
        SceneTheme t = theme == null ? ALL.get(0) : theme;
        g.drawImage(t.backdropImage(), 0, 0, null);
        g.drawImage(terrain(t, layoutId), 0, 0, null);
    }

    /**
     * 自定义平台布局的静态底图（双人闯关用）：主题背景 + 按给定平台列表离屏缓存的地面与平台。
     *
     * @param layoutId  调用方保证稳定的布局编号（同一编号 + 同一主题只构建一次）
     * @param platforms 平台列表（只含静态平台；吊桥等动态平台由调用方每帧绘制）
     */
    public static void paintCustomBase(Graphics2D g, SceneTheme theme, int layoutId,
                                       List<GameConfig.Platform> platforms) {
        SceneTheme t = theme == null ? ALL.get(0) : theme;
        g.drawImage(t.backdropImage(), 0, 0, null);
        g.drawImage(customTerrain(t, layoutId, platforms), 0, 0, null);
    }

    /**
     * 探索闯关宽世界静态底图：主题背景横向平铺 + 全程地面（按 800px 分段换种子拼铺）+ 全图平台。
     * 整张世界地形图按「主题 + 关卡编号」离屏缓存（尺寸 worldWidth×600），每帧只做一次大图贴图。
     *
     * @param levelId   关卡编号（同一编号 + 同一主题只构建一次）
     * @param platforms 关卡平台列表（全图坐标）
     * @param worldWidth 世界宽度（≥ 800）
     */
    public static void paintWideBase(Graphics2D g, SceneTheme theme, int levelId,
                                     List<GameConfig.Platform> platforms, int worldWidth) {
        SceneTheme t = theme == null ? ALL.get(0) : theme;
        g.drawImage(wideTerrain(t, levelId, platforms, worldWidth), 0, 0, null);
    }

    /** 画每帧空中粒子。 */
    public static void paintAir(Graphics2D g, SceneTheme theme, long frame) {
        SceneTheme t = theme == null ? ALL.get(0) : theme;
        t.paintAir(g, frame);
    }

    /** 画前景条（草叶 / 角落枝叶 / 雪堆等），带 2px 量化的微幅摆动。 */
    public static void paintForeground(Graphics2D g, SceneTheme theme, long frame) {
        SceneTheme t = theme == null ? ALL.get(0) : theme;
        double time = SceneArt.time(frame);
        for (SceneTheme.Strip s : t.foregroundStrips()) {
            int dx = 0;
            if (s.swayAmp() > 0) {
                dx = (int) Math.round(Math.sin(time * 1.6 + s.phase()) * s.swayAmp()) / 2 * 2;
            }
            g.drawImage(s.image(), s.x() + dx, s.y(), null);
        }
    }

    /** 画四角暗角覆盖层（全局只渲染一次）。 */
    public static void paintVignette(Graphics2D g) {
        if (vignette == null) {
            vignette = SceneArt.vignette();
        }
        g.drawImage(vignette, 0, 0, null);
    }

    /** 取（或构建）某主题在指定平台布局下的地面 + 平台透明图层。 */
    private static BufferedImage terrain(SceneTheme theme, int layoutId) {
        int index = indexOf(theme);
        if (index < 0) {
            index = 0;
        }
        int layout = layoutId;
        List<GameConfig.Platform> platforms;
        try {
            platforms = LevelCatalog.platformsFor(layout);
        } catch (RuntimeException e) {
            layout = 1;
            platforms = LevelCatalog.platformsFor(1);
        }
        long key = ((long) index << 8) | layout;
        return cachedTerrain(key, theme, platforms);
    }

    /**
     * 探索闯关宽地形图层：按「主题 + 关卡编号」缓存，缓存键占 2L&lt;&lt;40 位域，与单屏布局 / 双人布局互不冲突。
     * 背景按 800px 平铺，地面按 800px 分段换种子拼铺，平台按全图坐标绘制。
     */
    private static BufferedImage wideTerrain(SceneTheme theme, int levelId,
                                             List<GameConfig.Platform> platforms, int worldWidth) {
        int index = indexOf(theme);
        if (index < 0) {
            index = 0;
        }
        int width = Math.max(GameConfig.WORLD_WIDTH, worldWidth);
        long key = (2L << 40) | ((long) index << 32) | (levelId & 0xFFFFL);
        synchronized (TERRAIN_CACHE) {
            BufferedImage hit = TERRAIN_CACHE.get(key);
            if (hit != null) {
                return hit;
            }
        }
        List<GameConfig.Platform> list = platforms == null ? List.of() : platforms;
        BufferedImage im = new BufferedImage(width, SceneArt.H, BufferedImage.TYPE_INT_ARGB);
        Graphics2D g = im.createGraphics();
        try {
            g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_OFF);
            g.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_OFF);
            BufferedImage bg = theme.backdropImage();
            for (int x = 0; x < width; x += bg.getWidth()) {
                g.drawImage(bg, x, 0, null);
            }
            int seg = 0;
            for (int x = 0; x < width; x += SceneArt.W, seg++) {
                Graphics2D sg = (Graphics2D) g.create();
                try {
                    sg.translate(x, 0);
                    SceneArt.ground(sg, theme.grassColors(), theme.dirtColors(), theme.groundDecor(),
                            theme.terrainSeed() + seg * 131L);
                } finally {
                    sg.dispose();
                }
            }
            int i = 0;
            for (GameConfig.Platform p : list) {
                i++;
                SceneArt.platform(g, p.x(), p.y(), p.width(), p.height(),
                        theme.grassColors(), theme.dirtColors(), theme.terrainSeed() + 7L * i,
                        theme.crystalPlatforms(), theme.accentColor());
            }
        } finally {
            g.dispose();
        }
        synchronized (TERRAIN_CACHE) {
            TERRAIN_CACHE.put(key, im);
        }
        return im;
    }

    /** 自定义平台布局的地形图层（双人闯关）：按「主题 + 布局编号」缓存，与关卡布局缓存互不冲突。 */
    private static BufferedImage customTerrain(SceneTheme theme, int layoutId,
                                               List<GameConfig.Platform> platforms) {
        int index = indexOf(theme);
        if (index < 0) {
            index = 0;
        }
        long key = (1L << 40) | ((long) index << 32) | (layoutId & 0xFFFFL);
        return cachedTerrain(key, theme, platforms == null ? List.of() : platforms);
    }

    /** 按缓存键取地形图层；没有则渲染「地面 + 平台」并放入缓存。 */
    private static BufferedImage cachedTerrain(long key, SceneTheme theme,
                                               List<GameConfig.Platform> platforms) {
        synchronized (TERRAIN_CACHE) {
            BufferedImage hit = TERRAIN_CACHE.get(key);
            if (hit != null) {
                return hit;
            }
        }
        BufferedImage im = new BufferedImage(SceneArt.W, SceneArt.H, BufferedImage.TYPE_INT_ARGB);
        Graphics2D g = im.createGraphics();
        try {
            g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_OFF);
            g.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_OFF);
            SceneArt.ground(g, theme.grassColors(), theme.dirtColors(), theme.groundDecor(), theme.terrainSeed());
            int i = 0;
            for (GameConfig.Platform p : platforms) {
                i++;
                SceneArt.platform(g, p.x(), p.y(), p.width(), p.height(),
                        theme.grassColors(), theme.dirtColors(), theme.terrainSeed() + 7L * i,
                        theme.crystalPlatforms(), theme.accentColor());
            }
        } finally {
            g.dispose();
        }
        synchronized (TERRAIN_CACHE) {
            TERRAIN_CACHE.put(key, im);
        }
        return im;
    }
}
