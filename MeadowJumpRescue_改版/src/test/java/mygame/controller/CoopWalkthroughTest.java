package mygame.controller;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import mygame.model.CoopCatalog;
import mygame.model.CoopLevel;
import mygame.model.CoopProgress;
import mygame.model.GameState.Outcome;
import mygame.model.Player;
import org.junit.jupiter.api.Test;

/**
 * 双人闯关 10 关可通关性自动走查：完全用真实按键输入（{@link InputState}）驱动
 * {@link CoopController#stepFrame()}，不传送、不改坐标，按“玩家会走的路线”逐关证明可解。
 *
 * <p>两位角色的物理：水平约 4 px/帧；跳跃上升 105px、落回原高度共 29 帧（平移约 117px）；
 * 跳上高 84px 的平台第 21 帧落地（平移约 85px）；跳上高 90px 的平台第 20 帧落地（平移约 81px）。
 * 因此脚本里的起跳点都按这些帧数手工摆好。每关都断言：过关（CLEARED）、共享爱心一颗不掉、
 * 4 颗晶石全收、按 par 结算拿到 3★。</p>
 */
class CoopWalkthroughTest {

    // ===================== 通用输入原语 =====================

    private static void frame(CoopController c) {
        c.stepFrame();
    }

    /** 在当前高度允许的范围内向右/左走到 targetX（不按跳）。 */
    private static void walkTo(CoopController c, int i, int targetX) {
        for (int guard = 0; guard < 900; guard++) {
            int x = c.player(i).x;
            int d = targetX - x;
            if (Math.abs(d) <= 2) {
                break;
            }
            c.input(i).setLeft(d < 0);
            c.input(i).setRight(d > 0);
            frame(c);
        }
        stop(c, i);
    }

    /** 松开方向键并原地等落地（走下平台边缘时可能正悬空）。 */
    private static void settle(CoopController c, int i) {
        stop(c, i);
        for (int guard = 0; guard < 120 && !c.player(i).onGround; guard++) {
            frame(c);
        }
    }

    /** 走完后停住并等站稳。 */
    private static void walkAndSettle(CoopController c, int i, int targetX) {
        walkTo(c, i, targetX);
        settle(c, i);
    }

    private static void stop(CoopController c, int i) {
        c.input(i).setLeft(false);
        c.input(i).setRight(false);
    }

    /**
     * 原地起跳：按住 dir（-1 左 / 0 原地 / +1 右）并按下跳跃边沿，直到落回某个平面。
     */
    private static void hop(CoopController c, int i, int dir) {
        c.input(i).setLeft(dir < 0);
        c.input(i).setRight(dir > 0);
        c.input(i).setJump(true);
        frame(c);
        c.input(i).setJump(false);
        for (int guard = 0; guard < 90 && !c.player(i).onGround; guard++) {
            frame(c);
        }
        stop(c, i);
    }

    /** 站在单向平台上按一下“下穿”（S / ↓），穿过脚下这块平台并落稳。 */
    private static void dropThrough(CoopController c, int i) {
        stop(c, i);
        c.input(i).setDown(true);
        frame(c);
        c.input(i).setDown(false);
        for (int guard = 0; guard < 90 && !c.player(i).onGround; guard++) {
            frame(c);
        }
    }

    private static void assertStanding(CoopController c, int i, int expectedY, String what) {
        Player p = c.player(i);
        assertTrue(p.onGround, what + "：应站在平台上，实际 x=" + p.x + " y=" + p.y + " onGround=" + p.onGround);
        assertEquals(expectedY, p.y, what + "：落点高度不符，实际 x=" + p.x + " y=" + p.y);
    }

    private static void assertPerfectClear(CoopController c, int levelNumber) {
        CoopSnapshot s = c.snapshot();
        CoopLevel level = CoopCatalog.level(levelNumber);
        assertEquals(Outcome.CLEARED, c.outcome(), "第 " + levelNumber + " 关应能过关");
        assertEquals(Outcome.CLEARED, s.outcome());
        assertEquals(level.initialLives(), s.lives(), "全程不应受伤");
        assertEquals(2, s.redCollected(), "应集齐 2 颗红晶石");
        assertEquals(2, s.blueCollected(), "应集齐 2 颗蓝晶石");
        assertEquals(4, s.crystalsCollected());
        assertTrue(s.crystals().isEmpty(), "过关时场上不应还剩晶石");
        // 按用时与晶石结算应满 3★
        double sec = s.elapsedMs() / 1000.0;
        assertEquals(3, CoopProgress.computeStars(level, sec, s.crystalsCollected()),
                "第 " + levelNumber + " 关满分路线应在 par(" + level.parTimeSec() + "s) 内，实际 " + sec + "s");
    }

    // ===================== 第 1 关 初遇熔岩 =====================

    @Test
    void level1ChuYuRongYanIsSolvableWithAllCrystals() {
        CoopController c = new CoopController(CoopCatalog.level(1));

        // 炎(56)：原地跳上左上小平台 456 (x44..150)，顺手拿红晶石 @64 与护符 @112
        hop(c, 0, 0);
        assertStanding(c, 0, 408, "炎跳上左上小平台");
        assertEquals(1, c.snapshot().redCollected(), "平台上的红晶石应到手");
        walkTo(c, 0, 100);
        frame(c);
        assertEquals(0, c.snapshot().charmHolder(), "护符应归炎");
        // 走下平台落到地面并走到左压力板 160..216 踩住
        walkAndSettle(c, 0, 190);
        assertEquals(492, c.player(0).y);
        assertTrue(c.snapshot().platePressed(0), "炎应踩住左压力板");
        assertTrue(c.snapshot().bridgeUp(0), "桥 0 应升起");

        // 霜(96)：走到桥头起跳，站上桥 0 (226..400 @456)
        walkAndSettle(c, 1, 190);
        hop(c, 1, +1);
        assertStanding(c, 1, 408, "霜跳上桥 0");
        // 过桥落到中地面，拿蓝晶石 @414
        walkAndSettle(c, 1, 420);
        assertEquals(492, c.player(1).y);
        assertEquals(1, c.snapshot().blueCollected(), "霜应拾取中地面蓝晶石");
        // 霜本来就免水：直接蹚过水池 455..610（顺手拿浮在水面上的蓝晶石 @520）到右地面，
        // 踩右压力板 620..676 → 桥 1 升起
        walkAndSettle(c, 1, 648);
        assertEquals(2, c.snapshot().blueCollected(), "霜蹚水池时应拿到水面蓝晶石");
        assertTrue(c.snapshot().platePressed(1), "霜应踩住右压力板");
        assertTrue(c.snapshot().bridgeUp(1), "桥 1 应升起");

        // 炎：离开左板，穿过熔岩池（炎免火）到 370 起跳上桥 1 (450..614)
        walkAndSettle(c, 0, 370);
        hop(c, 0, +1);
        assertStanding(c, 0, 408, "炎跳上桥 1");
        // 过桥到右地面 690，原地跳上出口平台 450，左走到红门并拿红晶石 @644
        walkAndSettle(c, 0, 690);
        assertEquals(492, c.player(0).y);
        hop(c, 0, 0);
        assertStanding(c, 0, 402, "炎跳上出口平台");
        walkAndSettle(c, 0, 650);
        assertEquals(2, c.snapshot().redCollected(), "炎应拿到出口平台红晶石");
        assertTrue(c.snapshot().p1AtDoor(), "炎应站进红门");

        // 霜：右压力板原地跳上出口平台，右走到蓝门 716..756
        hop(c, 1, 0);
        assertStanding(c, 1, 402, "霜跳上出口平台");
        walkAndSettle(c, 1, 732);
        assertTrue(c.snapshot().p2AtDoor(), "霜应站进蓝门");
        assertEquals(2, c.snapshot().blueCollected(), "蓝晶石应已收齐");

        assertPerfectClear(c, 1);
    }

    // ===================== 第 2 关 镜湖石阶 =====================

    @Test
    void level2JingHuShiJieIsSolvableWithAllCrystals() {
        CoopController c = new CoopController(CoopCatalog.level(2));

        // 霜(88)：走到左压力板 128..184 踩住 → 桥 0 升起
        walkAndSettle(c, 1, 160);
        assertTrue(c.snapshot().platePressed(0), "霜应踩住左压力板");
        assertTrue(c.snapshot().bridgeUp(0));

        // 炎(44)：原地跳上平台 A (30..150 @450)，拿红晶石 @64 与护符 @112
        hop(c, 0, 0);
        assertStanding(c, 0, 402, "炎跳上平台 A");
        assertEquals(1, c.snapshot().redCollected());
        walkTo(c, 0, 100);
        frame(c);
        assertEquals(0, c.snapshot().charmHolder(), "护符应归炎");
        // 走下 A 落到左地面，在 175 起跳上桥 0 (200..380 @456)
        walkAndSettle(c, 0, 175);
        hop(c, 0, +1);
        assertStanding(c, 0, 408, "炎跳上桥 0");
        // 过桥落中地面，穿过熔岩池（炎免火）到右地面，踩右压力板 640..696 → 桥 1 升起
        walkAndSettle(c, 0, 400);
        assertEquals(492, c.player(0).y);
        walkAndSettle(c, 0, 660);
        assertEquals(492, c.player(0).y);
        assertTrue(c.snapshot().platePressed(1), "炎应踩住右压力板");
        assertTrue(c.snapshot().bridgeUp(1), "桥 1 应升起");

        // 霜：离开左板，蹚过水池 230..350 到中地面拿蓝晶石 @412
        walkAndSettle(c, 1, 414);
        assertEquals(1, c.snapshot().blueCollected());
        // 走到 425 起跳上桥 1 (436..630 @456)
        walkAndSettle(c, 1, 425);
        hop(c, 1, +1);
        assertStanding(c, 1, 408, "霜跳上桥 1");
        // 过桥落到右地面，在 628 起跳上台阶平台 (700..796 @450)
        walkAndSettle(c, 1, 660);
        assertEquals(492, c.player(1).y);
        walkAndSettle(c, 1, 628);
        hop(c, 1, +1);
        assertStanding(c, 1, 402, "霜跳上台阶平台");
        // 台阶上右移拿蓝晶石 @760，原地跳上高台 (620..790 @360)
        walkAndSettle(c, 1, 742);
        assertEquals(2, c.snapshot().blueCollected());
        hop(c, 1, 0);
        assertStanding(c, 1, 312, "霜跳上高台");
        walkAndSettle(c, 1, 736);
        assertTrue(c.snapshot().p2AtDoor(), "霜应站进蓝门");

        // 炎：离开右板左走到 628 起跳上台阶平台，原地跳高台拿红晶石 @698，进红门 640..680
        walkAndSettle(c, 0, 628);
        hop(c, 0, +1);
        assertStanding(c, 0, 402, "炎跳上台阶平台");
        hop(c, 0, 0);
        assertStanding(c, 0, 312, "炎跳上高台");
        assertEquals(2, c.snapshot().redCollected(), "炎应拿到高台红晶石");
        walkAndSettle(c, 0, 640);
        assertTrue(c.snapshot().p1AtDoor(), "炎应站进红门");

        assertPerfectClear(c, 2);
    }

    // ===================== 第 3 关 互换彼岸 =====================

    @Test
    void level3HuHuanBiAnIsSolvableWithAllCrystals() {
        CoopController c = new CoopController(CoopCatalog.level(3));

        // 霜(700)：左走到右压力板 600..656 踩住 → 桥 0 升起（跨水池 230..350）
        walkAndSettle(c, 1, 628);
        assertTrue(c.snapshot().platePressed(0) && c.snapshot().bridgeUp(0));

        // 炎(56)：右移到 80 原地跳上左平台 (96..212 @450)，拿红晶石 @108 与护符 @146
        walkAndSettle(c, 0, 80);
        hop(c, 0, 0);
        assertStanding(c, 0, 402, "炎跳上左平台");
        assertEquals(1, c.snapshot().redCollected());
        walkTo(c, 0, 130);
        frame(c);
        assertEquals(0, c.snapshot().charmHolder(), "护符应归炎");
        // 向右走下平台落上桥 0 (200..380 @456 与平台 450 高差 6px)，过桥到 400 落到中地面
        walkAndSettle(c, 0, 240);
        assertStanding(c, 0, 408, "炎从平台走上桥 0");
        walkAndSettle(c, 0, 400);
        assertEquals(492, c.player(0).y);
        // 回走到中压力板 352..408 踩住 → 桥 1 升起（跨熔岩池 450..580）
        walkAndSettle(c, 0, 366);
        assertTrue(c.snapshot().platePressed(1) && c.snapshot().bridgeUp(1));

        // 霜：离开右板左走到 598 起跳左行上桥 1 (420..610 @456)
        walkAndSettle(c, 1, 598);
        hop(c, 1, -1);
        assertStanding(c, 1, 408, "霜跳上桥 1");
        // 过桥到 380 落中地面，右移拿蓝晶石 @416
        walkAndSettle(c, 1, 380);
        assertEquals(492, c.player(1).y);
        walkAndSettle(c, 1, 412);
        assertEquals(1, c.snapshot().blueCollected());
        // 向左蹚过水池 230..350（霜免水）到左地面 170，原地跳上左平台拿蓝晶石 @180
        walkAndSettle(c, 1, 170);
        hop(c, 1, 0);
        assertStanding(c, 1, 402, "霜跳上左平台");
        assertEquals(2, c.snapshot().blueCollected());
        // 从平台向左走下，落到左地面蓝门 24..64
        walkAndSettle(c, 1, 32);
        assertEquals(492, c.player(1).y);
        assertTrue(c.snapshot().p2AtDoor(), "霜应站进蓝门");

        // 炎：离开中板，穿过熔岩池（炎免火）到右地面，原地跳上右平台 (640..756 @450) 拿红晶石 @672
        walkAndSettle(c, 0, 672);
        assertEquals(492, c.player(0).y);
        hop(c, 0, 0);
        assertStanding(c, 0, 402, "炎跳上右平台");
        assertEquals(2, c.snapshot().redCollected());
        // 从平台右端走下落到右地面，回到红门 736..776
        walkAndSettle(c, 0, 760);
        assertEquals(492, c.player(0).y);
        walkAndSettle(c, 0, 740);
        assertTrue(c.snapshot().p1AtDoor(), "炎应站进红门");

        assertPerfectClear(c, 3);
    }

    // ===================== 第 4 关 云梯回廊 =====================

    @Test
    void level4YunTiHuiLangIsSolvableWithAllCrystals() {
        CoopController c = new CoopController(CoopCatalog.level(4));

        // 霜(78)：原地跳上平台 A (20..130 @450)，落点正压石板 0 (70..126) → 桥 0 升起
        hop(c, 1, 0);
        assertStanding(c, 1, 402, "霜跳上平台 A");
        frame(c);
        assertTrue(c.snapshot().platePressed(0), "霜应踩住平台 A 上的石板 0");
        assertTrue(c.snapshot().bridgeUp(0));

        // 炎(34)：原地跳上平台 A，拿红晶石 @30，沿 A → 桥 0 → 平台 B (300..430 @450) 走到 350 踩石板 1 → 桥 1 升起
        hop(c, 0, 0);
        assertStanding(c, 0, 402, "炎跳上平台 A");
        assertEquals(1, c.snapshot().redCollected());
        walkTo(c, 0, 350);
        frame(c);
        assertStanding(c, 0, 402, "炎沿桥 0 走到平台 B");
        assertTrue(c.snapshot().platePressed(1), "炎应踩住平台 B 上的石板 1");
        assertTrue(c.snapshot().bridgeUp(1), "桥 1 应升起");

        // 霜：离开 A，蹚过水池（霜免水）到地面 360 处捡护符 @360，原地跳上平台 B，右移拿蓝晶石 @396
        walkAndSettle(c, 1, 360);
        assertEquals(492, c.player(1).y);
        assertEquals(1, c.snapshot().charmHolder(), "护符应归霜");
        hop(c, 1, 0);
        assertStanding(c, 1, 402, "霜跳上平台 B");
        walkAndSettle(c, 1, 380);
        assertEquals(1, c.snapshot().blueCollected());
        // 从平台 B 起跳右行上桥 1 (420..540 @360)，走到最高层 D (520..780 @360) 搬蓝晶石 @756
        hop(c, 1, +1);
        assertStanding(c, 1, 312, "霜跳上桥 1");
        walkAndSettle(c, 1, 742);
        assertEquals(312, c.player(1).y);
        assertEquals(2, c.snapshot().blueCollected());
        // 回走到最高层上的石板 2 (524..580 @360) 踩住（与炎的石板 1 并联控桥 1）
        walkAndSettle(c, 1, 552);
        assertTrue(c.snapshot().platePressed(2), "霜应踩住最高层石板 2");
        assertTrue(c.snapshot().bridgeUp(1), "石板 2 接力后桥 1 仍应升起");

        // 炎：离开石板 1（桥 1 由霜的石板 2 托住），从平台 B 起跳右行上桥 1 → D，拿红晶石 @594
        hop(c, 0, +1);
        assertStanding(c, 0, 312, "炎跳上桥 1");
        walkAndSettle(c, 0, 640);
        assertEquals(312, c.player(0).y);
        assertEquals(2, c.snapshot().redCollected());
        assertTrue(c.snapshot().p1AtDoor(), "炎应站进红门");

        // 霜：离开石板 2，右走到蓝门 700..740
        walkAndSettle(c, 1, 700);
        assertTrue(c.snapshot().p2AtDoor(), "霜应站进蓝门");

        assertPerfectClear(c, 4);
    }

    // ===================== 第 5 关 熔心之巅 =====================

    @Test
    void level5RongXinZhiDianIsSolvableWithAllCrystals() {
        CoopController c = new CoopController(CoopCatalog.level(5));

        // 霜(376)：右走到中压力板 416..472 踩住 → 桥 0 升起（跨水池 170..300）
        walkAndSettle(c, 1, 444);
        assertTrue(c.snapshot().platePressed(0) && c.snapshot().bridgeUp(0));

        // 炎(322)：左移 310（中地面 300..500 与桥 0 160..330 有重叠），原地跳上桥 0，过桥到左地面
        walkAndSettle(c, 0, 310);
        hop(c, 0, 0);
        assertStanding(c, 0, 408, "炎跳上桥 0");
        // 沿桥左行到 126，走出桥左端落到左地面，正踩压力板 1 (100..156) → 桥 1 升起（跨熔岩池 500..630）
        walkAndSettle(c, 0, 126);
        assertEquals(492, c.player(0).y);
        assertTrue(c.snapshot().platePressed(1), "炎应踩住左地面压力板 1");
        assertTrue(c.snapshot().bridgeUp(1), "桥 1 应升起");

        // 霜：离开中板到 452（脚下中地面，身体右缘 484 与桥 1 左端 470.. 重叠但不碰熔岩池 500..），原地跳上桥 1
        walkAndSettle(c, 1, 452);
        hop(c, 1, 0);
        assertStanding(c, 1, 408, "霜跳上桥 1");
        // 过桥到右地面，原地跳上 R1 (654..784 @450)，右移拿蓝晶石 @740，跳 R2 (634..764 @360)，
        // 左移到 670 再跳上右塔顶 TR (490..690 @270)，左移拿蓝晶石 @620，进蓝门 528..568
        walkAndSettle(c, 1, 660);
        assertEquals(492, c.player(1).y);
        hop(c, 1, 0);
        assertStanding(c, 1, 402, "霜跳上右塔 R1");
        walkAndSettle(c, 1, 730);
        assertEquals(1, c.snapshot().blueCollected());
        hop(c, 1, 0);
        assertStanding(c, 1, 312, "霜跳上右塔 R2");
        walkAndSettle(c, 1, 670);
        hop(c, 1, 0);
        assertStanding(c, 1, 222, "霜跳上右塔顶 TR");
        walkAndSettle(c, 1, 600);
        assertEquals(2, c.snapshot().blueCollected());
        walkAndSettle(c, 1, 530);
        assertTrue(c.snapshot().p2AtDoor(), "霜应站进右塔顶蓝门");

        // 炎：离开左地面压力板 1，原地跳上 L1 (16..146 @450)，左移拿红晶石 @30，
        // 原地跳 L2 (36..166 @360) 右移拿护符 @84，再跳左塔顶 TL (110..310 @270)，右移拿红晶石 @160，进红门 246..286
        hop(c, 0, 0);
        assertStanding(c, 0, 402, "炎跳上左塔 L1");
        walkAndSettle(c, 0, 26);
        assertEquals(1, c.snapshot().redCollected());
        hop(c, 0, 0);
        assertStanding(c, 0, 312, "炎跳上左塔 L2");
        walkAndSettle(c, 0, 80);
        assertEquals(0, c.snapshot().charmHolder(), "护符应归炎");
        hop(c, 0, 0);
        assertStanding(c, 0, 222, "炎跳上左塔顶 TL");
        walkAndSettle(c, 0, 150);
        assertEquals(2, c.snapshot().redCollected());
        walkAndSettle(c, 0, 246);
        assertTrue(c.snapshot().p1AtDoor(), "炎应站进左塔顶红门");

        assertPerfectClear(c, 5);
    }

    // ===================== 第 6 关 三池回环 =====================

    @Test
    void level6SanChiHuiHuanIsSolvableWithAllCrystals() {
        CoopController c = new CoopController(CoopCatalog.level(6));

        // 霜(100)：蹚过左侧水池到中岛，踩住石板 0 → 桥 0 升起
        walkAndSettle(c, 1, 320);
        assertEquals(492, c.player(1).y);
        assertTrue(c.snapshot().platePressed(0), "霜应踩住中岛石板 0");
        assertTrue(c.snapshot().bridgeUp(0), "桥 0 应升起");

        // 炎(52)：原地跳上左平台 LP，顺手拿红晶石 @48 与护符 @80；按 S 下穿回左地面
        hop(c, 0, 0);
        assertStanding(c, 0, 402, "炎跳上左平台 LP");
        assertEquals(1, c.snapshot().redCollected(), "左平台红晶石应到手");
        assertEquals(0, c.snapshot().charmHolder(), "护符应归炎");
        dropThrough(c, 0);
        assertStanding(c, 0, 492, "炎下穿回左地面");

        // 炎：在 130 起跳右上桥 0，过桥落中岛，穿过熔岩池到右中岛 512 踩住石板 1 → 桥 1 升起
        walkAndSettle(c, 0, 130);
        hop(c, 0, +1);
        assertStanding(c, 0, 408, "炎跳上桥 0");
        walkAndSettle(c, 0, 512);
        assertEquals(492, c.player(0).y);
        assertTrue(c.snapshot().platePressed(1), "炎应踩住右中岛石板 1");
        assertTrue(c.snapshot().bridgeUp(1), "桥 1 应升起");

        // 霜：离开石板 0，从中岛右行起跳上桥 1，过桥落到右中岛 520，再原地跳上高台 MP 踩住石板 2
        hop(c, 1, +1);
        assertStanding(c, 1, 408, "霜跳上桥 1");
        walkAndSettle(c, 1, 520);
        assertEquals(492, c.player(1).y);
        hop(c, 1, 0);
        assertStanding(c, 1, 402, "霜跳上右中岛高台 MP");
        assertTrue(c.snapshot().platePressed(2), "霜应踩住高台石板 2");
        assertTrue(c.snapshot().bridgeUp(2), "桥 2 应升起");
        assertEquals(1, c.snapshot().blueCollected(), "高台上的蓝晶石应到手");

        // 炎：离开石板 1 右移到 556，起跳右上桥 2，过桥落到右岸，再连跳两级上顶层 RT
        walkAndSettle(c, 0, 556);
        hop(c, 0, +1);
        assertStanding(c, 0, 408, "炎跳上桥 2");
        walkAndSettle(c, 0, 760);
        assertEquals(492, c.player(0).y);
        hop(c, 0, 0);
        assertStanding(c, 0, 402, "炎跳上右岸台阶 RS");
        hop(c, 0, 0);
        assertStanding(c, 0, 312, "炎跳上顶层 RT");
        assertEquals(2, c.snapshot().redCollected(), "顶层红晶石应到手");
        walkAndSettle(c, 0, 710);
        assertTrue(c.snapshot().p1AtDoor(), "炎应站进红门");

        // 霜：从高台石板 2 下穿回地面，蹚过右侧水池到右岸 720，连跳两级上顶层，拿蓝晶石并进蓝门
        dropThrough(c, 1);
        assertStanding(c, 1, 492, "霜下穿回右中岛地面");
        walkAndSettle(c, 1, 720);
        assertEquals(492, c.player(1).y);
        hop(c, 1, 0);
        assertStanding(c, 1, 402, "霜跳上右岸台阶 RS");
        assertEquals(2, c.snapshot().blueCollected(), "台阶上的蓝晶石应到手");
        hop(c, 1, 0);
        assertStanding(c, 1, 312, "霜跳上顶层 RT");
        walkAndSettle(c, 1, 660);
        assertTrue(c.snapshot().p2AtDoor(), "霜应站进蓝门");

        assertPerfectClear(c, 6);
    }

    // ===================== 第 7 关 彼岸交锁 =====================

    @Test
    void level7BiAnJiaoSuoIsSolvableWithAllCrystals() {
        CoopController c = new CoopController(CoopCatalog.level(7));

        // 霜(750)：左跳上右高台 RP，压住石板 0 → 桥 0 升起；再原地跳上塔顶 R2 取蓝晶石 @672
        hop(c, 1, -1);
        assertStanding(c, 1, 402, "霜跳上右高台 RP");
        assertTrue(c.snapshot().platePressed(0), "霜应踩住 RP 上石板 0");
        assertTrue(c.snapshot().bridgeUp(0), "桥 0 应升起");
        hop(c, 1, 0);
        assertStanding(c, 1, 312, "霜跳上右塔顶 R2");
        assertEquals(1, c.snapshot().blueCollected(), "R2 上的蓝晶石应到手");
        // 下穿回高台 RP：落回石板 0 上，继续替炎压着桥 0
        dropThrough(c, 1);
        assertStanding(c, 1, 402, "霜下穿回高台 RP");
        assertTrue(c.snapshot().platePressed(0), "落回高台后仍应压住石板 0");

        // 炎(40)：原地跳上左平台 LP 拿红晶石 @36，下穿回地面，在 148 起跳右上桥 0 过水池
        hop(c, 0, 0);
        assertStanding(c, 0, 402, "炎跳上左平台 LP");
        assertEquals(1, c.snapshot().redCollected(), "LP 红晶石应到手");
        dropThrough(c, 0);
        assertStanding(c, 0, 492, "炎下穿回左地面");
        walkAndSettle(c, 0, 148);
        hop(c, 0, +1);
        assertStanding(c, 0, 408, "炎跳上桥 0");
        walkAndSettle(c, 0, 350);
        assertEquals(492, c.player(0).y);

        // 炎：原地跳上中岛高台 MP，踩住石板 1 → 桥 1 升起；右移 396 拿护符 @400
        hop(c, 0, 0);
        assertStanding(c, 0, 402, "炎跳上中岛高台 MP");
        assertTrue(c.snapshot().platePressed(1), "炎应踩住 MP 上石板 1");
        assertTrue(c.snapshot().bridgeUp(1), "桥 1 应升起");
        walkTo(c, 0, 396);
        frame(c);
        assertTrue(c.snapshot().platePressed(1), "炎在石板上走到 396 仍应压住");
        assertEquals(0, c.snapshot().charmHolder(), "护符应归炎");

        // 霜：下穿到右地面（桥 0 落下），左移到桥 1 右半 620（避开熔岩池 500..590 与 RP 660..740 的投影），原地跳上桥 1（由炎托住），
        // 过桥落中岛，再蹚过水池到左岸
        dropThrough(c, 1);
        assertStanding(c, 1, 492, "霜下穿回右地面");
        walkAndSettle(c, 1, 620);
        hop(c, 1, 0);
        assertStanding(c, 1, 408, "霜跳上桥 1");
        walkAndSettle(c, 1, 150);
        assertEquals(492, c.player(1).y);

        // 霜：左移 120 原地跳上 LP 拿蓝晶石 @110，右移 128 再跳上左塔 LT，最后左移进蓝门
        walkAndSettle(c, 1, 120);
        hop(c, 1, 0);
        assertStanding(c, 1, 402, "霜跳上左平台 LP");
        assertEquals(2, c.snapshot().blueCollected(), "LP 蓝晶石应到手");
        walkAndSettle(c, 1, 128);
        hop(c, 1, 0);
        assertStanding(c, 1, 312, "霜跳上左塔 LT");
        walkAndSettle(c, 1, 118);
        assertTrue(c.snapshot().p2AtDoor(), "霜应站进蓝门");

        // 炎：离开 MP 落到中岛 480，穿过熔岩池到右地面 690，跳上 RP 取红晶石 @700，再上 R2 进红门
        walkAndSettle(c, 0, 480);
        assertEquals(492, c.player(0).y);
        walkAndSettle(c, 0, 690);
        assertEquals(492, c.player(0).y);
        hop(c, 0, 0);
        assertStanding(c, 0, 402, "炎跳上右高台 RP");
        assertEquals(2, c.snapshot().redCollected(), "RP 红晶石应到手");
        hop(c, 0, 0);
        assertStanding(c, 0, 312, "炎跳上右塔顶 R2");
        walkAndSettle(c, 0, 724);
        assertTrue(c.snapshot().p1AtDoor(), "炎应站进红门");

        assertPerfectClear(c, 7);
    }

    // ===================== 第 8 关 悬阶迷阵 =====================

    @Test
    void level8XuanJieMiZhenIsSolvableWithAllCrystals() {
        CoopController c = new CoopController(CoopCatalog.level(8));

        // 霜(72)：原地跳上左台 A，压住石板 0 → 桥 0 升起
        hop(c, 1, 0);
        assertStanding(c, 1, 402, "霜跳上左台 A");
        assertTrue(c.snapshot().platePressed(0), "霜应踩住左台石板 0");
        assertTrue(c.snapshot().bridgeUp(0), "桥 0 应升起");

        // 炎(28)：原地跳上 A（顺手拿红晶石 @32），沿 A → 桥 0 → 中台 B 走到 310 踩石板 1 → 桥 1 升起
        hop(c, 0, 0);
        assertStanding(c, 0, 402, "炎跳上左台 A");
        assertEquals(1, c.snapshot().redCollected(), "左台红晶石应到手");
        walkTo(c, 0, 310);
        frame(c);
        assertStanding(c, 0, 402, "炎沿桥 0 走到中台 B");
        assertTrue(c.snapshot().platePressed(1), "炎应踩住中台石板 1");
        assertTrue(c.snapshot().bridgeUp(1), "桥 1 应升起");

        // 霜：下穿回左地面，蹚水到中地 330 拿护符，原地跳上中台 B，右移到 368 起跳右上桥 1
        dropThrough(c, 1);
        assertStanding(c, 1, 492, "霜下穿回左地面");
        walkAndSettle(c, 1, 330);
        assertEquals(1, c.snapshot().charmHolder(), "护符应归霜");
        hop(c, 1, 0);
        assertStanding(c, 1, 402, "霜跳上中台 B");
        walkAndSettle(c, 1, 368);
        hop(c, 1, +1);
        assertStanding(c, 1, 312, "霜跳上桥 1");

        // 霜：沿桥 1 走到顶层 D，踩住石板 2（与石板 1 并联控桥 1）；途中拿桥上的蓝晶石 @474
        walkAndSettle(c, 1, 540);
        assertStanding(c, 1, 312, "霜沿桥 1 走上顶层 D");
        assertTrue(c.snapshot().platePressed(2), "霜应踩住顶层石板 2");
        assertTrue(c.snapshot().bridgeUp(1), "石板 2 接力后桥 1 仍应升起");
        assertEquals(1, c.snapshot().blueCollected(), "桥 1 上的蓝晶石应到手");

        // 炎：离开石板 1，沿中台 B 走到 368 跳上桥 1（由霜的石板 2 托住），走到顶层 628 踩石板 3 → 桥 2 升起
        walkAndSettle(c, 0, 368);
        hop(c, 0, +1);
        assertStanding(c, 0, 312, "炎跳上桥 1");
        walkAndSettle(c, 0, 628);
        assertEquals(2, c.snapshot().redCollected(), "顶层红晶石 @600 应到手");
        assertTrue(c.snapshot().platePressed(3), "炎应踩住顶层石板 3");
        assertTrue(c.snapshot().bridgeUp(2), "桥 2 应升起");

        // 霜：从顶层原地跳上第三层吊桥 B2，左走到左塔 U，沿途拿蓝晶石 @186，踩住并联石板 4
        hop(c, 1, 0);
        assertStanding(c, 1, 222, "霜跳上第三层吊桥 B2");
        walkAndSettle(c, 1, 140);
        assertEquals(2, c.snapshot().blueCollected(), "左塔蓝晶石应到手");
        assertTrue(c.snapshot().platePressed(4), "霜应踩住左塔并联石板 4");
        assertTrue(c.snapshot().bridgeUp(2), "石板 4 接力后桥 2 仍应升起");

        // 炎：离开石板 3 左移到 545，原地跳上 B2，沿桥左行到左塔 U，进红门 212..252
        walkAndSettle(c, 0, 545);
        hop(c, 0, 0);
        assertStanding(c, 0, 222, "炎跳上第三层吊桥 B2");
        walkAndSettle(c, 0, 224);
        assertTrue(c.snapshot().p1AtDoor(), "炎应站进红门");

        // 霜：离开石板 4，沿左塔走进蓝门 258..298
        walkAndSettle(c, 1, 250);
        assertTrue(c.snapshot().p2AtDoor(), "霜应站进蓝门");

        assertPerfectClear(c, 8);
    }

    // ===================== 第 9 关 星陨双城 =====================

    @Test
    void level9XingYunShuangChengIsSolvableWithAllCrystals() {
        CoopController c = new CoopController(CoopCatalog.level(9));

        // 炎(24)：跳上左高台 LP 拿红晶石 @26，下穿回左地面待命
        hop(c, 0, 0);
        assertStanding(c, 0, 402, "炎跳上左高台 LP");
        assertEquals(1, c.snapshot().redCollected(), "LP 红晶石应到手");
        dropThrough(c, 0);
        assertStanding(c, 0, 492, "炎下穿回左地面");

        // 霜(760)：穿过右侧水池到右中地 446，踩住石板 0 → 桥 0 升起
        walkAndSettle(c, 1, 446);
        assertEquals(492, c.player(1).y);
        assertTrue(c.snapshot().platePressed(0), "霜应踩住右中地石板 0");
        assertTrue(c.snapshot().bridgeUp(0), "桥 0 应升起");

        // 炎：左地面 120 起跳右上桥 0，过桥落中地，穿熔岩（拿护符 @400）到右中地 530 踩住石板 1 → 桥 1 升起
        walkAndSettle(c, 0, 120);
        hop(c, 0, +1);
        assertStanding(c, 0, 408, "炎跳上桥 0");
        walkAndSettle(c, 0, 530);
        assertEquals(492, c.player(0).y);
        assertEquals(0, c.snapshot().charmHolder(), "火池上的护符应归炎");
        assertTrue(c.snapshot().platePressed(1), "炎应踩住右中地石板 1");
        assertTrue(c.snapshot().bridgeUp(1), "桥 1 应升起");

        // 霜：离开石板 0，原地跳上桥 1（由炎托住），一路向左过桥（顺手拿桥面蓝晶石 @350）、
        // 落中地、蹚过左侧水池到左岸 100，正好踩住石板 2 → 桥 2 升起
        hop(c, 1, 0);
        assertStanding(c, 1, 408, "霜跳上桥 1");
        walkAndSettle(c, 1, 100);
        assertEquals(492, c.player(1).y);
        assertEquals(1, c.snapshot().blueCollected(), "桥面上的蓝晶石应到手");
        assertTrue(c.snapshot().platePressed(2), "霜应踩住左岸石板 2");
        assertTrue(c.snapshot().bridgeUp(2), "桥 2 应升起");

        // 炎：离开石板 1，右移到 540 原地跳上桥 2（由霜的石板 2 托住），过桥落到右岸 760，
        // 连跳两级上右塔 RT，顺手拿红晶石 @760，左移进红门 668..708
        walkAndSettle(c, 0, 540);
        hop(c, 0, 0);
        assertStanding(c, 0, 408, "炎跳上桥 2");
        walkAndSettle(c, 0, 760);
        assertEquals(492, c.player(0).y);
        hop(c, 0, 0);
        assertStanding(c, 0, 402, "炎跳上右塔踏板 RS");
        hop(c, 0, 0);
        assertStanding(c, 0, 312, "炎跳上右塔 RT");
        assertEquals(2, c.snapshot().redCollected(), "RT 红晶石应到手");
        walkAndSettle(c, 0, 668);
        assertTrue(c.snapshot().p1AtDoor(), "炎应站进红门");

        // 霜：离开石板 2 左移到 80，原地跳上 LP 拿蓝晶石 @72，再原地跳上左塔 LT，右移进蓝门 104..144
        walkAndSettle(c, 1, 80);
        hop(c, 1, 0);
        assertStanding(c, 1, 402, "霜跳上左高台 LP");
        assertEquals(2, c.snapshot().blueCollected(), "LP 蓝晶石应到手");
        hop(c, 1, 0);
        assertStanding(c, 1, 312, "霜跳上左塔 LT");
        walkAndSettle(c, 1, 110);
        assertTrue(c.snapshot().p2AtDoor(), "霜应站进蓝门");

        assertPerfectClear(c, 9);
    }

    // ===================== 第 10 关 熔渊终试 =====================

    @Test
    void level10RongYuanZhongShiIsSolvableWithAllCrystals() {
        CoopController c = new CoopController(CoopCatalog.level(10));

        // 开局：霜(300) 正好站在中地石板 0 上 → 桥 0 升起
        frame(c);
        assertTrue(c.snapshot().platePressed(0), "霜出生即踩住中地石板 0");
        assertTrue(c.snapshot().bridgeUp(0), "桥 0 开局升起");

        // 炎(130)：在 130 起跳右上桥 0，过桥穿熔岩到右中地 494，跳上高台 GP 拿护符 @496 与红晶石 @518，
        // 下穿落回地面正好踩住石板 1 → 桥 1 升起
        hop(c, 0, +1);
        assertStanding(c, 0, 408, "炎跳上桥 0");
        walkAndSettle(c, 0, 494);
        assertEquals(492, c.player(0).y);
        hop(c, 0, 0);
        assertStanding(c, 0, 402, "炎跳上右中地高台 GP");
        assertEquals(0, c.snapshot().charmHolder(), "高台上的护符应归炎");
        assertEquals(1, c.snapshot().redCollected(), "GP 红晶石应到手");
        dropThrough(c, 0);
        assertStanding(c, 0, 492, "炎下穿落回右中地");
        assertTrue(c.snapshot().platePressed(1), "炎应踩住右中地石板 1");
        assertTrue(c.snapshot().bridgeUp(1), "桥 1 应升起");

        // 霜：离开石板 0，在 300 起跳右上桥 1（由炎托住），过桥落到右中地 560，
        // 跳上 GP 拿蓝晶石 @548，下穿落回地面踩住石板 2 → 桥 2 升起
        hop(c, 1, +1);
        assertStanding(c, 1, 408, "霜跳上桥 1");
        walkAndSettle(c, 1, 560);
        assertEquals(492, c.player(1).y);
        hop(c, 1, 0);
        assertStanding(c, 1, 402, "霜跳上右中地高台 GP");
        assertEquals(1, c.snapshot().blueCollected(), "GP 蓝晶石应到手");
        dropThrough(c, 1);
        assertStanding(c, 1, 492, "霜下穿落回右中地");
        assertTrue(c.snapshot().platePressed(2), "霜应踩住右中地石板 2");
        assertTrue(c.snapshot().bridgeUp(2), "桥 2 应升起");

        // 炎：离开石板 1，右移到 560 起跳右上桥 2，过桥落到右岸 760，跳上 RP 拿红晶石 @760，下穿回右岸
        walkAndSettle(c, 0, 560);
        hop(c, 0, +1);
        assertStanding(c, 0, 408, "炎跳上桥 2");
        walkAndSettle(c, 0, 760);
        assertEquals(492, c.player(0).y);
        hop(c, 0, 0);
        assertStanding(c, 0, 402, "炎跳上右岸高台 RP");
        assertEquals(2, c.snapshot().redCollected(), "RP 红晶石应到手");
        dropThrough(c, 0);
        assertStanding(c, 0, 492, "炎下穿落回右岸");

        // 炎：左移 670（避开水池 600..660 与 RP 712..800 的投影）原地跳上桥 2（由霜的石板 2 托住），原路折返：过桥落右中地 520，穿熔岩回中地 300
        walkAndSettle(c, 0, 670);
        hop(c, 0, 0);
        assertStanding(c, 0, 408, "炎跳回桥 2");
        walkAndSettle(c, 0, 520);
        assertEquals(492, c.player(0).y);
        walkAndSettle(c, 0, 300);
        assertEquals(492, c.player(0).y);

        // 霜：离开石板 2，穿过右侧水池到右岸 700，踩住并联石板 3（688..748）→ 桥 0 再次升起；
        // 炎从 300 起跳左上桥 0，过桥回到左岸 110
        walkAndSettle(c, 1, 700);
        assertEquals(492, c.player(1).y);
        assertTrue(c.snapshot().platePressed(3), "霜应踩住右岸并联石板 3");
        assertTrue(c.snapshot().bridgeUp(0), "石板 3 应托住桥 0");
        hop(c, 0, -1);
        assertStanding(c, 0, 408, "炎跳上桥 0");
        walkAndSettle(c, 0, 110);
        assertEquals(492, c.player(0).y);

        // 炎：原地跳上 LP，左移到 60，再原地跳上左塔 LT，右走进红门 98..138
        hop(c, 0, 0);
        assertStanding(c, 0, 402, "炎跳上左高台 LP");
        walkAndSettle(c, 0, 60);
        hop(c, 0, 0);
        assertStanding(c, 0, 312, "炎跳上左塔 LT");
        walkAndSettle(c, 0, 100);
        assertTrue(c.snapshot().p1AtDoor(), "炎应站进红门");

        // 霜：离开石板 3，原地跳上 RP，再跳上右塔 RT，左移 680 拿蓝晶石 @676，右移 712 进蓝门
        hop(c, 1, 0);
        assertStanding(c, 1, 402, "霜跳上右岸高台 RP");
        hop(c, 1, 0);
        assertStanding(c, 1, 312, "霜跳上右塔 RT");
        walkAndSettle(c, 1, 680);
        assertEquals(2, c.snapshot().blueCollected(), "RT 蓝晶石应到手");
        walkAndSettle(c, 1, 712);
        assertTrue(c.snapshot().p2AtDoor(), "霜应站进蓝门");

        assertPerfectClear(c, 10);
    }
}
