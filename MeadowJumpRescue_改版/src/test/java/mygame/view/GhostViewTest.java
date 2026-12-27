package mygame.view;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.awt.Graphics2D;
import java.awt.image.BufferedImage;
import java.util.ArrayList;
import java.util.List;
import java.util.Random;
import mygame.controller.CoopController;
import mygame.controller.GameController;
import mygame.model.Ball;
import mygame.model.CoopCatalog;
import mygame.model.Enemy;
import mygame.model.GameMode;
import mygame.model.GhostTrace;
import org.junit.jupiter.api.Test;

/**
 * 幽灵残影的视图冒烟测试：有幽灵的帧与无幽灵的帧只在幽灵所在的小块区域内不同，
 * 证明残影确实被画出来了、且没有污染画面其它部分。
 */
class GhostViewTest {

    private static BufferedImage render(GameController c) {
        BufferedImage img = new BufferedImage(800, 600, BufferedImage.TYPE_INT_ARGB);
        Graphics2D g = img.createGraphics();
        try {
            GameRenderer.draw(g, c.snapshot(), "");
        } finally {
            g.dispose();
        }
        return img;
    }

    private static BufferedImage renderCoop(CoopController c) {
        BufferedImage img = new BufferedImage(800, 600, BufferedImage.TYPE_INT_ARGB);
        Graphics2D g = img.createGraphics();
        try {
            CoopRenderer.draw(g, c.snapshot());
        } finally {
            g.dispose();
        }
        return img;
    }

    /** 构造一条长度 {@code frames}、每帧都停在同一位置的轨迹。 */
    private static GhostTrace stillTrace(int frames, int x, int y) {
        List<GhostTrace.Sample> samples = new ArrayList<>(frames);
        for (int i = 0; i < frames; i++) {
            samples.add(new GhostTrace.Sample(x, y, 0, false));
        }
        return GhostTrace.of(samples);
    }

    @Test
    void ghostIsDrawnOnlyInsideItsOwnBox() {
        GameController c = new GameController(GameMode.ENDLESS, null, new Random(3));
        c.state().sprites().removeIf(s -> s instanceof Ball || s instanceof Enemy);
        for (int i = 0; i < 10; i++) {
            c.stepFrame();
        }
        long frame = c.snapshot().frameIndex();
        BufferedImage without = render(c);

        // 幽灵放在左侧地面 (100, 492)，玩家在出生点 (384, 492)，互不重叠
        c.setGhost(stillTrace((int) frame + 1, 100, 492));
        BufferedImage with = render(c);

        int diffInside = 0;
        int diffOutside = 0;
        for (int y = 0; y < 600; y++) {
            for (int x = 0; x < 800; x++) {
                if (without.getRGB(x, y) == with.getRGB(x, y)) {
                    continue;
                }
                if (y < 40) {
                    continue; // 顶部 HUD 会多出"幽灵同屏"提示，单独由下面的断言覆盖
                }
                boolean inBox = x >= 100 - 6 && x <= 100 + 32 + 6 && y >= 492 - 6 && y <= 492 + 48 + 6;
                if (inBox) {
                    diffInside++;
                } else {
                    diffOutside++;
                }
            }
        }
        assertTrue(diffInside > 200, "幽灵残影应画出可见像素，实际差异 " + diffInside);
        assertEquals(0, diffOutside, "幽灵不应改变自己包围盒以外的画面");

        // 顶部 HUD 的"幽灵同屏"提示只在有幽灵时出现
        int diffHud = 0;
        for (int y = 0; y < 40; y++) {
            for (int x = 0; x < 800; x++) {
                if (without.getRGB(x, y) != with.getRGB(x, y)) {
                    diffHud++;
                }
            }
        }
        assertTrue(diffHud > 20, "有幽灵时 HUD 应显示\"幽灵同屏\"提示，实际差异 " + diffHud);
    }

    @Test
    void coopGhostsAreDrawnForBothPlayers() {
        CoopController c = new CoopController(CoopCatalog.level(1));
        for (int i = 0; i < 10; i++) {
            c.stepFrame();
        }
        long frame = c.snapshot().frameIndex();
        BufferedImage without = renderCoop(c);

        c.setGhosts(stillTrace((int) frame + 1, 60, 492), stillTrace((int) frame + 1, 700, 492));
        BufferedImage with = renderCoop(c);

        int diff = 0;
        for (int y = 0; y < 600; y++) {
            for (int x = 0; x < 800; x++) {
                if (without.getRGB(x, y) != with.getRGB(x, y)) {
                    diff++;
                }
            }
        }
        assertTrue(diff > 400, "两名玩家的幽灵都应画出可见像素，实际差异 " + diff);
    }
}
