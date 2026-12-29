package mygame.view;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.awt.Graphics2D;
import java.awt.image.BufferedImage;
import java.util.List;
import mygame.controller.ExploreController;
import mygame.controller.ExploreSnapshot;
import mygame.model.ExploreCatalog;
import mygame.model.ExploreLevel;
import mygame.model.GameConfig;
import mygame.model.Player;
import mygame.model.Weapon;
import org.junit.jupiter.api.Test;

/**
 * 探索闯关 C3 踩板限时藤门视图测试：场景锈红棘门 / 倒计时条（满 / 减少 / 告警变红）/ 压力板（未踩 / 踩住）、
 * 视口裁剪、HUD 提示位（棘门关闭 / 踩板开启 / 优先级 / 过期）、小地图与全屏图板门标记、
 * 第 3 关统计行与按关卡动态图例。
 */
class ExploreTimedGateViewTest {

    private static final int GROUND = GameConfig.GROUND_TOP;

    // 与 ExploreRenderer 一致的断言用色值
    private static final int THORN_VINE = 0xFF7A3B24;
    private static final int THORN_VINE_DARK = 0xFF5E2C1C;
    private static final int THORN_HI = 0xFFC96A3A;
    private static final int THORN_THORN = 0xFFE8A45C;
    private static final int THORN_EMBER_OFF = 0xFF4E2A1E;
    private static final int THORN_GLOW = 0xFFFFB347;
    private static final int THORN_WARN = 0xFFFF6B4A;
    private static final int PLATE_TOP = 0xFF6E4A3A;
    private static final int PLATE_HI = 0xFFA06A48;
    private static final int PLATE_IDLE_RUNE = 0xFFC98A4A;
    private static final int PLATE_BASE = 0xFF3A2B2A;
    private static final int PLATE_ACTIVE = 0xFFFFB347;
    private static final int PLATE_ACTIVE_HI = 0xFFFFE066;

    private static final int MAP_UNKNOWN = 0xFF0A121E;
    private static final int MAP_PLATE = 0xFFFFB347;
    private static final int MAP_TIMED_GATE = 0xFFFF5C7A;
    private static final int MAP_TIMED_GATE_OPEN = 0xFFFFD24A;
    private static final int MAP_KEY = 0xFFFFD24A;
    private static final int MAP_GATE = 0xFFFF8A5C;
    private static final int MAP_WALL = 0xFF9ACB55;

    // ===================== 场景像素 =====================

    @Test
    void sceneDrawsClosedGateAndIdlePlate() {
        ExploreController c = new ExploreController(arena(300, 600), -1, null, Weapon.SWORD);
        BufferedImage img = renderScene(c.snapshot());

        // 关闭的棘门：锈红藤格（亮 / 暗交替）+ 藤梁 + 棘刺 + 烬纹徽记
        assertEquals(THORN_VINE, img.getRGB(626, 282), "棘门藤格应画成锈红亮格");
        assertEquals(THORN_VINE_DARK, img.getRGB(634, 282), "棘门藤格应画成锈红暗格");
        assertEquals(THORN_THORN, img.getRGB(602, 238), "门顶应有棘刺");
        assertEquals(THORN_THORN, img.getRGB(597, 261), "门侧应摆动棘刺");
        assertEquals(THORN_HI, img.getRGB(621, 386), "中央应有烬纹徽记高光");
        assertTrue(countColor(img, 600, 240, 647, 539, THORN_VINE) > 100, "关闭时应画整面藤格");

        // 未踩压力板：石座 + 顶面高光 + 呼吸符文 + 头顶小箭头
        assertEquals(PLATE_HI, img.getRGB(305, 534), "压力板顶面应有高光");
        assertEquals(PLATE_IDLE_RUNE, img.getRGB(330, 537), "未踩时符文应亮起");
        assertEquals(PLATE_IDLE_RUNE, img.getRGB(331, 522), "未踩时板顶应有小箭标");
        assertNotEquals(THORN_GLOW, img.getRGB(620, 225), "关闭时门顶不应有倒计时条");
        assertNotEquals(THORN_WARN, img.getRGB(620, 225));
    }

    @Test
    void openGateShowsGuideColumnsAndCountdownBar() {
        ExploreController c = new ExploreController(arena(300, 600), -1, null, Weapon.SWORD);
        pinPlayerAt(c.player(), 320); // 踩在 300..364 的板上
        c.stepFrame();
        ExploreSnapshot open = c.snapshot();
        assertTrue(open.timedGates().get(0).open());
        assertEquals(3000.0, open.timedGates().get(0).remainMs(), 1e-6);
        BufferedImage full = renderScene(open);

        // 开门后不再绘制藤格主体，只剩底部断桩（断桩位于前景草条下方，这里只验证门身藤格已消失）
        assertEquals(0, countColor(full, 600, 260, 647, 520, THORN_VINE)
                + countColor(full, 600, 260, 647, 520, THORN_VINE_DARK), "开门后门身藤格应消失");
        // 满剩余：倒计时条整条琥珀色 + 两侧余辉柱到顶
        assertEquals(THORN_GLOW, full.getRGB(620, 225), "满剩余时倒计时条应整条亮琥珀");
        assertEquals(THORN_GLOW, full.getRGB(602, 300), "满剩余时余辉柱应延伸至顶部");
        assertEquals(THORN_GLOW, full.getRGB(644, 300), "右侧也应有余辉柱");

        // 踩住压力板：下沉亮琥珀 + 顶面高光
        assertEquals(PLATE_ACTIVE, full.getRGB(305, 537), "踩住时压力板应亮琥珀");
        assertEquals(PLATE_ACTIVE_HI, full.getRGB(305, 536), "踩住时压力板顶面应更亮");

        // 离开板 140 帧（≈2333ms）：剩余约 667ms < 800ms → 倒计时条缩短并变红
        pinPlayerAt(c.player(), 420);
        for (int i = 0; i < 140; i++) {
            c.stepFrame();
        }
        ExploreSnapshot low = c.snapshot();
        assertTrue(low.timedGates().get(0).open(), "140 帧时仍在开启窗口");
        double remain = low.timedGates().get(0).remainMs();
        assertTrue(remain > 500 && remain < 800, "剩余应低于 800ms 告警阈值，实际 " + remain);
        BufferedImage warn = renderScene(low);
        // 填充宽度 ≈ 40 × remain / 3000 ≈ 9px：填充区是告警红，后方是暗底
        assertEquals(THORN_WARN, warn.getRGB(606, 226), "告警时倒计时条填充应变红");
        assertEquals(THORN_EMBER_OFF, warn.getRGB(630, 226), "缩短后后半段应露出暗底");
        // 余辉柱高度按比例缩到 ≈ 56px（底部附近仍是红，顶部已无柱）
        assertEquals(THORN_WARN, warn.getRGB(602, 500), "告警时余辉柱应也变红");
        assertNotEquals(THORN_GLOW, warn.getRGB(602, 300), "剩余不足时余辉柱不应再顶到上方");
        assertNotEquals(THORN_WARN, warn.getRGB(602, 300));
    }

    @Test
    void sceneSkipsTimedGateAndPlateOutsideViewport() {
        ExploreController c = new ExploreController(arena(900, 1300), -1, null, Weapon.SWORD);
        BufferedImage start = renderScene(c.snapshot());
        assertEquals(0, countTimedPalette(start, 0, 0, 799, 599), "视口外的板 / 门不应被绘制");

        // 把玩家挪到 1100 → 相机滚到 583，板（屏幕 317）与门（屏幕 717）进入视口
        pinPlayerAt(c.player(), 1100);
        c.stepFrame();
        ExploreSnapshot snap = c.snapshot();
        assertTrue(snap.camX() > 0);
        BufferedImage near = renderScene(snap);
        assertTrue(countTimedPalette(near, 280, 200, 790, 545) > 100, "进入视口后应绘制棘门 / 压力板");
        int gateScreenX = 1300 - snap.camX();
        assertTrue(countColor(near, gateScreenX, 240, gateScreenX + 47, 539, THORN_VINE) > 50,
                "棘门应画在屏幕 x=" + gateScreenX);
    }

    // ===================== HUD 提示位 =====================

    @Test
    void hudHintsReflectGateBlockedAndPlateOpenedWithPriorityAndExpiry() {
        ExploreController c = new ExploreController(arena(100, 600), -1, null, Weapon.SWORD);
        Player p = c.player();
        assertEquals("", ExploreRenderer.hudHintText(c.snapshot()), "开局无提示");

        // 1) 撞上关闭的棘门 → 挡路提示
        pinPlayerAt(p, 600 - Player.WIDTH);
        c.input().setRight(true);
        for (int i = 0; i < 60; i++) {
            c.stepFrame();
        }
        c.input().setRight(false);
        assertTrue(c.snapshot().timedGateBlockedAtMs() >= 0);
        assertEquals("棘门紧闭 —— 踩上压力板开门", ExploreRenderer.hudHintText(c.snapshot()));
        assertDoesNotThrow(() -> renderHud(c.snapshot()));

        // 2) 回头踩板：即使撞门提示还没过期（1.6s），也应优先显示「棘门已开启」
        pinPlayerAt(p, 120);
        c.stepFrame();
        assertTrue(c.isTimedGateOpen(0));
        assertEquals("棘门已开启 —— 快通过", ExploreRenderer.hudHintText(c.snapshot()));
        assertDoesNotThrow(() -> renderHud(c.snapshot()));

        // 3) 离开后 110 帧（≈1833ms）：踩板提示（1.8s）与撞门提示（1.6s）都过期 → 归空
        pinPlayerAt(p, 450);
        for (int i = 0; i < 110; i++) {
            c.stepFrame();
        }
        assertTrue(c.isTimedGateOpen(0), "此时门还开着");
        assertEquals("", ExploreRenderer.hudHintText(c.snapshot()));

        // 4) 等门自动关闭后再撞：挡路提示重新出现
        for (int i = 0; i < 80; i++) {
            c.stepFrame();
        }
        assertFalse(c.isTimedGateOpen(0));
        pinPlayerAt(p, 600 - Player.WIDTH);
        c.input().setRight(true);
        for (int i = 0; i < 30; i++) {
            c.stepFrame();
        }
        c.input().setRight(false);
        assertEquals("棘门紧闭 —— 踩上压力板开门", ExploreRenderer.hudHintText(c.snapshot()));
    }

    // ===================== 小地图 / 全屏图 =====================

    @Test
    void minimapShowsPlateAndGateMarkersOnlyInRevealedRoomAndUpdatesOpenColor() {
        ExploreController c = new ExploreController(ExploreCatalog.level(3), -1, null, Weapon.SWORD);
        c.player().invincibleFrames = 1_000_000;
        // 板 1 中心 (1082,536) → 小地图 (683,90)；门 1 中心 (1234,390) → 小地图 (691,69)
        int plateGx = ExploreRenderer.MAP_X + (int) Math.round(1082 * ExploreRenderer.MAP_W / 3200.0);
        int plateGy = ExploreRenderer.MAP_Y + (int) Math.round(536 * ExploreRenderer.MAP_H / 600.0);
        int gateGx = ExploreRenderer.MAP_X + (int) Math.round(1234 * ExploreRenderer.MAP_W / 3200.0);
        int gateGy = ExploreRenderer.MAP_Y + (int) Math.round(390 * ExploreRenderer.MAP_H / 600.0);

        // 开局只亮房 1：房 2 里的板 1 / 门 1 不画（仍为空白深底）
        BufferedImage start = renderHud(c.snapshot());
        assertEquals(MAP_UNKNOWN, start.getRGB(plateGx, plateGy), "房 2 未探索时不应画压力板标记");
        assertEquals(MAP_UNKNOWN, start.getRGB(gateGx - 2, gateGy + 1), "房 2 未探索时不应画棘门标记");

        // 进入房 2 后回到 700：房 2 已亮，板 / 门标记出现（用 900 避开 1050 的压力板）
        pinPlayerAt(c.player(), 900);
        c.stepFrame();
        pinPlayerAt(c.player(), 700);
        c.stepFrame();
        BufferedImage revealed = renderHud(c.snapshot());
        assertEquals(MAP_PLATE, revealed.getRGB(plateGx, plateGy), "已亮房间应画琥珀色压力板标记");
        assertEquals(MAP_TIMED_GATE, revealed.getRGB(gateGx - 2, gateGy + 1), "关闭的棘门应画玫红标记");

        // 踩板开门后（相机跟着到门附近）：门标记变金色，板标记仍是琥珀
        pinPlayerAt(c.player(), 1082);
        c.stepFrame();
        assertTrue(c.isTimedGateOpen(0));
        BufferedImage opened = renderHud(c.snapshot());
        assertEquals(MAP_TIMED_GATE_OPEN, opened.getRGB(gateGx - 2, gateGy + 1), "开启的棘门标记应变金色");
        assertNotEquals(MAP_TIMED_GATE, opened.getRGB(gateGx - 2, gateGy + 1));
    }

    @Test
    void fullMapShowsPlateAndGateMarkersAndStatForLevelThree() {
        ExploreController c = new ExploreController(ExploreCatalog.level(3), -1, null, Weapon.SWORD);
        c.player().invincibleFrames = 1_000_000;
        for (int x : new int[] {300, 700, 1400, 2000, 2650}) {
            pinPlayerAt(c.player(), x);
            c.stepFrame();
        }
        ExploreSnapshot snap = c.snapshot();
        ExploreLevel level = ExploreCatalog.level(3);
        assertEquals(100, snap.fog().percent(), "走遍 5 个房间块应 100% 探索");
        String stat = ExploreRenderer.fullMapStatText(snap, level);
        assertTrue(stat.contains("已发现 5/5 个区域"), "统计行应含已发现 5/5 个区域: " + stat);
        assertTrue(stat.contains("棘门 0/2 开启"), "统计行应含棘门 0/2 开启: " + stat);
        assertFalse(stat.contains("钥匙"), "第 3 关无钥匙段: " + stat);
        assertFalse(stat.contains("藤蔓墙"), "第 3 关无藤蔓墙段: " + stat);

        BufferedImage map = renderFullMap(snap);
        // 门 1 全屏图中心 → (327,260)：双立柱 + 顶梁的玫红门形
        int gateGx = ExploreRenderer.FULL_MAP_X
                + (int) Math.round(1234 * ExploreRenderer.FULL_MAP_W / 3200.0);
        int gateGy = ExploreRenderer.FULL_MAP_Y
                + (int) Math.round(390 * ExploreRenderer.FULL_MAP_H / 600.0);
        assertEquals(MAP_TIMED_GATE, map.getRGB(gateGx - 3, gateGy + 1), "全屏图应画玫红棘门标记");
        assertEquals(MAP_TIMED_GATE, map.getRGB(gateGx + 2, gateGy + 1), "全屏图应画棘门右立柱");
        // 板 1 全屏图 → 琥珀扁条
        int plateGx = ExploreRenderer.FULL_MAP_X
                + (int) Math.round(1082 * ExploreRenderer.FULL_MAP_W / 3200.0);
        int plateGy = ExploreRenderer.FULL_MAP_Y
                + (int) Math.round(536 * ExploreRenderer.FULL_MAP_H / 600.0);
        assertEquals(MAP_PLATE, map.getRGB(plateGx, plateGy), "全屏图应画琥珀压力板标记");

        // 踩板开门后：统计 1/2 开启，门 1 标记变金色
        pinPlayerAt(c.player(), 1082);
        c.stepFrame();
        assertTrue(c.isTimedGateOpen(0));
        ExploreSnapshot opened = c.snapshot();
        assertTrue(ExploreRenderer.fullMapStatText(opened, level).contains("棘门 1/2 开启"));
        BufferedImage mapOpen = renderFullMap(opened);
        assertEquals(MAP_TIMED_GATE_OPEN, mapOpen.getRGB(gateGx - 3, gateGy + 1), "开启后棘门标记变金色");
    }

    @Test
    void dynamicLegendOnlyListsMechanicMarkersRelevantToLevel() {
        // 第 1 关：图例有钥匙 + 藤蔓闸门，没有藤墙 / 棘门 / 压力板
        ExploreSnapshot l1 = new ExploreController(ExploreCatalog.level(1)).snapshot();
        BufferedImage m1 = renderFullMap(l1);
        assertTrue(countColor(m1, 0, 372, 799, 384, MAP_KEY) > 0, "第 1 关图例应含钥匙色块");
        assertEquals(0, countColor(m1, 0, 372, 799, 384, MAP_TIMED_GATE), "第 1 关图例不应含限时藤门");
        assertEquals(0, countColor(m1, 0, 372, 799, 384, MAP_PLATE), "第 1 关图例不应含压力板");

        // 第 2 关：有藤墙，没有钥匙 / 闸门 / 棘门 / 压力板
        ExploreSnapshot l2 = new ExploreController(ExploreCatalog.level(2)).snapshot();
        BufferedImage m2 = renderFullMap(l2);
        assertTrue(countColor(m2, 0, 372, 799, 384, MAP_WALL) > 0, "第 2 关图例应含可破坏藤蔓墙色块");
        assertEquals(0, countColor(m2, 0, 372, 799, 384, MAP_KEY), "第 2 关图例不应再列钥匙");
        assertEquals(0, countColor(m2, 0, 372, 799, 384, MAP_GATE), "第 2 关图例不应再列藤蔓闸门");
        assertEquals(0, countColor(m2, 0, 372, 799, 384, MAP_TIMED_GATE));
        assertEquals(0, countColor(m2, 0, 372, 799, 384, MAP_PLATE));

        // 第 3 关：有限时藤门 + 压力板，没有钥匙 / 闸门 / 藤墙
        ExploreSnapshot l3 = new ExploreController(ExploreCatalog.level(3)).snapshot();
        BufferedImage m3 = renderFullMap(l3);
        assertTrue(countColor(m3, 0, 372, 799, 384, MAP_TIMED_GATE) > 0, "第 3 关图例应含限时藤门色块");
        assertTrue(countColor(m3, 0, 372, 799, 384, MAP_PLATE) > 0, "第 3 关图例应含压力板色块");
        assertEquals(0, countColor(m3, 0, 372, 799, 384, MAP_KEY), "第 3 关图例不应含钥匙");
        assertEquals(0, countColor(m3, 0, 372, 799, 384, MAP_GATE), "第 3 关图例不应含藤蔓闸门");
        assertEquals(0, countColor(m3, 0, 372, 799, 384, MAP_WALL), "第 3 关图例不应含藤蔓墙");

        // 第 1 / 2 关快照里的板门列表为空，整幅 HUD + 全屏图绘制不抛异常
        assertTrue(l1.plates().isEmpty() && l1.timedGates().isEmpty());
        assertTrue(l2.plates().isEmpty() && l2.timedGates().isEmpty());
        assertDoesNotThrow(() -> renderHud(l3));
        assertDoesNotThrow(() -> renderFullMap(l3));
    }

    // ===================== 工具 =====================

    /** 1600 宽试验场：一块压力板 (plateX,532,64×8) + 一座限时藤门 (gateX,240,48×300, 3000ms)。 */
    private static ExploreLevel arena(int plateX, int gateX) {
        return new ExploreLevel(1, "棘门试验场", 1600, 0,
                60, GROUND - Player.HEIGHT,
                List.of(), List.of(), List.of(), List.of(), List.of(),
                1560, GROUND - ExploreLevel.GOAL_HEIGHT, 30.0,
                List.of(), List.of(),
                List.of(new ExploreLevel.Room(0, 1600, "全程")), List.of(),
                List.of(new ExploreLevel.PressurePlate(plateX, 532, 64, 8)),
                List.of(new ExploreLevel.TimedGate(gateX, 240, 48, 300, 3000)));
    }

    private static void pinPlayerAt(Player p, int x) {
        p.x = x;
        p.y = GROUND - Player.HEIGHT;
        p.onGround = true;
        p.vy = 0;
    }

    private static BufferedImage renderScene(ExploreSnapshot snap) {
        BufferedImage img = new BufferedImage(800, 600, BufferedImage.TYPE_INT_ARGB);
        Graphics2D g = img.createGraphics();
        try {
            ExploreRenderer.drawScene(g, snap);
        } finally {
            g.dispose();
        }
        return img;
    }

    private static BufferedImage renderHud(ExploreSnapshot snap) {
        BufferedImage img = new BufferedImage(800, 600, BufferedImage.TYPE_INT_ARGB);
        Graphics2D g = img.createGraphics();
        try {
            ExploreRenderer.draw(g, snap);
        } finally {
            g.dispose();
        }
        return img;
    }

    private static BufferedImage renderFullMap(ExploreSnapshot snap) {
        BufferedImage img = new BufferedImage(800, 600, BufferedImage.TYPE_INT_ARGB);
        Graphics2D g = img.createGraphics();
        try {
            ExploreRenderer.draw(g, snap);
            ExploreRenderer.drawFullMap(g, snap);
        } finally {
            g.dispose();
        }
        return img;
    }

    private static int countColor(BufferedImage img, int x0, int y0, int x1, int y1, int color) {
        int n = 0;
        for (int y = y0; y <= y1; y++) {
            for (int x = x0; x <= x1; x++) {
                if (img.getRGB(x, y) == color) {
                    n++;
                }
            }
        }
        return n;
    }

    private static int countTimedPalette(BufferedImage img, int x0, int y0, int x1, int y1) {
        int n = 0;
        for (int y = y0; y <= y1; y++) {
            for (int x = x0; x <= x1; x++) {
                int rgb = img.getRGB(x, y);
                if (rgb == THORN_VINE || rgb == THORN_VINE_DARK || rgb == THORN_HI
                        || rgb == THORN_THORN || rgb == THORN_EMBER_OFF
                        || rgb == PLATE_TOP || rgb == PLATE_HI || rgb == PLATE_BASE) {
                    n++;
                }
            }
        }
        return n;
    }
}
