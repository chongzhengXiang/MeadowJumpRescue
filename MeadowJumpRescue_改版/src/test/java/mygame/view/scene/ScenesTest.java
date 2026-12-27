package mygame.view.scene;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.awt.Graphics2D;
import java.awt.image.BufferedImage;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Random;
import java.util.Set;
import mygame.controller.FrameSnapshot;
import mygame.controller.GameController;
import mygame.model.GameMode;
import mygame.model.LevelCatalog;
import mygame.model.StageSpec;
import mygame.view.GameRenderer;
import org.junit.jupiter.api.Test;

/**
 * 场景主题系统测试：8 套主题的注册与唯一性、关卡固定 / 非关卡随机的选场景规则、
 * 平台布局解析，以及每套主题都能完整渲染（静态底图 + 空气粒子 + 前景 + 暗角 + 整屏 HUD）。
 */
class ScenesTest {

    @Test
    void registersEightUniqueThemes() {
        List<SceneTheme> all = Scenes.all();
        assertEquals(8, all.size());
        Set<String> ids = new HashSet<>();
        Set<String> names = new HashSet<>();
        for (SceneTheme t : all) {
            assertNotNull(t);
            assertTrue(ids.add(t.id()), "duplicate scene id: " + t.id());
            assertTrue(names.add(t.name()), "duplicate scene name: " + t.name());
            assertEquals(4, t.grassColors().length, t.id() + " grass colors");
            assertEquals(4, t.dirtColors().length, t.id() + " dirt colors");
            assertNotNull(t.groundDecor());
            assertTrue(Scenes.indexOf(t) >= 0);
        }
        assertEquals("meadow", all.get(0).id());
        assertEquals("snowfield", all.get(5).id());
    }

    @Test
    void levelModeMapsStagesToFixedThemes() {
        assertEquals("meadow", Scenes.forStage(1).id());
        assertEquals("starlit", Scenes.forStage(2).id());
        assertEquals("swamp", Scenes.forStage(3).id());
        assertEquals("thorn-dusk", Scenes.forStage(4).id());
        assertEquals("lava", Scenes.forStage(5).id());
        // 越界关号不抛异常，按取模兜底
        assertNotNull(Scenes.forStage(0));
        assertNotNull(Scenes.forStage(6));
        assertNotNull(Scenes.forStage(-3));
        assertEquals(Scenes.all().size(), Scenes.all().stream().map(SceneTheme::id).distinct().count());
    }

    @Test
    void randomRunSeedIsDeterministicAndCoversAllThemes() {
        Set<String> seen = new HashSet<>();
        for (int seed = 0; seed < 8; seed++) {
            SceneTheme t = Scenes.forRun(seed);
            assertSame(t, Scenes.forRun(seed));
            assertSame(t, Scenes.forRun(seed + 8));
            seen.add(t.id());
        }
        assertEquals(8, seen.size(), "seed 0..7 should cover every theme");
        // 负数与极大值同样稳定落回主题表内
        assertNotNull(Scenes.forRun(-1));
        assertNotNull(Scenes.forRun(Integer.MIN_VALUE));
        assertNotNull(Scenes.forRun(Integer.MAX_VALUE));
        assertSame(Scenes.forRun(-1), Scenes.forRun(7));
    }

    @Test
    void snapshotDecidesSceneByMode() {
        // 关卡：即使场景种子非 0，也按关号固定
        FrameSnapshot level = snapshot(GameMode.LEVELS, 4, 12345);
        assertEquals("thorn-dusk", Scenes.forSnapshot(level).id());
        // 非关卡：按场景种子随机
        FrameSnapshot timed = snapshot(GameMode.TIMED, 0, 5);
        assertEquals("snowfield", Scenes.forSnapshot(timed).id());
        assertEquals(Scenes.forRun(5).id(), Scenes.forSnapshot(timed).id());
        assertSame(Scenes.forSnapshot(timed), Scenes.forSnapshot(timed));
        assertEquals("meadow", Scenes.forSnapshot(null).id());
    }

    @Test
    void layoutOfMatchesStageAndMode() {
        FrameSnapshot s1 = snapshot(GameMode.LEVELS, 1, 0);
        FrameSnapshot s3 = snapshot(GameMode.LEVELS, 3, 0);
        FrameSnapshot s4 = snapshot(GameMode.LEVELS, 4, 0);
        FrameSnapshot s5 = snapshot(GameMode.LEVELS, 5, 0);
        assertEquals(LevelCatalog.stage(1).layoutId(), Scenes.layoutOf(s1));
        assertEquals(LevelCatalog.stage(3).layoutId(), Scenes.layoutOf(s3));
        assertEquals(LevelCatalog.stage(4).layoutId(), Scenes.layoutOf(s4));
        assertEquals(LevelCatalog.stage(5).layoutId(), Scenes.layoutOf(s5));
        assertEquals(GameMode.TIMED.layoutId(), Scenes.layoutOf(snapshot(GameMode.TIMED, 0, 1)));
        assertEquals(GameMode.SURVIVAL.layoutId(), Scenes.layoutOf(snapshot(GameMode.SURVIVAL, 0, 1)));
        assertEquals(GameMode.ENDLESS.layoutId(), Scenes.layoutOf(snapshot(GameMode.ENDLESS, 0, 1)));
        // 非法数据兜底到布局 1
        assertEquals(1, Scenes.layoutOf(null));
        assertEquals(1, Scenes.layoutOf(snapshot(GameMode.LEVELS, 99, 0)));
    }

    @Test
    void controllerPublishesSceneSeedPerRun() {
        GameController level = new GameController(GameMode.LEVELS, LevelCatalog.stage(2), new Random(1));
        assertEquals(0, level.snapshot().sceneSeed(), "关卡模式场景固定，种子为 0");
        assertEquals("starlit", Scenes.forSnapshot(level.snapshot()).id());

        for (GameMode mode : new GameMode[]{GameMode.TIMED, GameMode.SURVIVAL, GameMode.ENDLESS}) {
            GameController c = new GameController(mode, null, new Random(1));
            int seed = c.snapshot().sceneSeed();
            assertTrue(seed >= 1 && seed <= Integer.MAX_VALUE, mode + " seed in range: " + seed);
            // 同一局多帧种子不变，场景不跳
            c.stepFrame();
            c.stepFrame();
            assertEquals(seed, c.snapshot().sceneSeed(), mode + " seed stable within a run");
            assertEquals(Scenes.forRun(seed).id(), Scenes.forSnapshot(c.snapshot()).id());
        }
    }

    @Test
    void everyThemeRendersFullFrame() {
        // 5 个关卡主题用真实控制器快照，其余用随机模式快照，整屏绘制（含 HUD）不应抛异常
        for (SceneTheme theme : Scenes.all()) {
            int idx = Scenes.indexOf(theme);
            FrameSnapshot snap;
            if (idx < 5) {
                StageSpec spec = LevelCatalog.stage(idx + 1);
                GameController c = new GameController(GameMode.LEVELS, spec, new Random(3));
                c.stepFrame();
                snap = c.snapshot();
                assertEquals(theme.id(), Scenes.forSnapshot(snap).id());
            } else {
                snap = snapshot(GameMode.TIMED, 0, idx);
            }
            BufferedImage img = new BufferedImage(800, 600, BufferedImage.TYPE_INT_ARGB);
            Graphics2D g = img.createGraphics();
            try {
                GameRenderer.draw(g, snap, "");
            } finally {
                g.dispose();
            }
            // 画面不能是纯色 / 空白：至少有上百种颜色，且下半部地面不透明
            Set<Integer> colors = new HashSet<>();
            for (int y = 0; y < 600; y += 3) {
                for (int x = 0; x < 800; x += 3) {
                    colors.add(img.getRGB(x, y));
                }
            }
            assertTrue(colors.size() > 120, theme.id() + " too few colors: " + colors.size());
            int ground = img.getRGB(400, 570);
            assertEquals(0xFF, (ground >>> 24) & 0xFF, theme.id() + " ground should be opaque");
            assertNotNull(theme.backdropImage());
            assertEquals(800, theme.backdropImage().getWidth());
            assertEquals(540, theme.backdropImage().getHeight());
            assertFalse(theme.foregroundStrips().isEmpty(), theme.id() + " needs foreground strips");
        }
    }

    @Test
    void everyLayoutRendersWithoutError() {
        BufferedImage img = new BufferedImage(800, 600, BufferedImage.TYPE_INT_ARGB);
        Graphics2D g = img.createGraphics();
        try {
            for (SceneTheme theme : Scenes.all()) {
                for (int layout = 1; layout <= 5; layout++) {
                    Scenes.paintBase(g, theme, layout);
                }
                Scenes.paintAir(g, theme, 777);
                Scenes.paintForeground(g, theme, 777);
                Scenes.paintVignette(g);
            }
            // 空主题 / 空快照兜底不崩
            Scenes.paintBase(g, null, 999);
            Scenes.paintAir(g, null, 1);
            Scenes.paintForeground(g, null, 1);
        } finally {
            g.dispose();
        }
    }

    // ===================== 辅助：构造只读快照 =====================

    private static FrameSnapshot snapshot(GameMode mode, int stageNumber, int sceneSeed) {
        FrameSnapshot.PlayerView pv =
                new FrameSnapshot.PlayerView(360, 492, 32, 48, 0, false, true, false, false, false);
        List<FrameSnapshot.CoinView> coins = new ArrayList<>();
        coins.add(new FrameSnapshot.CoinView(140, 497));
        coins.add(new FrameSnapshot.CoinView(420, 497));
        return new FrameSnapshot(
                mode, stageNumber, "", null, 0, 10L,
                pv, List.copyOf(coins), List.of(), List.of(), List.of(),
                0, 0, 0, 0, 10_000.0, 0.0, false, null, false, false, sceneSeed, 0, null);
    }
}
