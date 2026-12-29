package mygame.model;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.BitSet;
import java.util.List;
import org.junit.jupiter.api.Test;

/**
 * 探索迷雾格网模型测试：格网尺寸、坐标归格、房间块点亮（markRoom / markRoomAt / snapToRooms）、
 * 百分比、位串编解码与裁剪。
 */
class ExploreFogTest {

    private static final int WORLD_W = 1600;

    /** 第 1 关的 3 个房间块：房 1 列 0–3、房 2 列 4–7、房 3 列 8–9。 */
    private static final List<ExploreLevel.Room> ROOMS = List.of(
            new ExploreLevel.Room(0, 640, "林间入口"),
            new ExploreLevel.Room(640, 640, "藤蔓高台"),
            new ExploreLevel.Room(1280, 320, "终点林地"));

    @Test
    void gridDimensionsFollowWorldWidth() {
        assertEquals(10, ExploreFog.cols(1600));
        assertEquals(5, ExploreFog.cols(800));
        assertEquals(11, ExploreFog.cols(1601));
        assertEquals(4, ExploreFog.rows());
        assertEquals(40, ExploreFog.cellCount(1600));
        assertEquals(20, ExploreFog.cellCount(800));
        assertThrows(IllegalArgumentException.class, () -> ExploreFog.cols(799));
    }

    @Test
    void coordinatesClampIntoGridCells() {
        assertEquals(0, ExploreFog.colOf(0, 1600));
        assertEquals(0, ExploreFog.colOf(159, 1600));
        assertEquals(1, ExploreFog.colOf(160, 1600));
        assertEquals(9, ExploreFog.colOf(1599, 1600));
        assertEquals(9, ExploreFog.colOf(99999, 1600));
        assertEquals(0, ExploreFog.colOf(-50, 1600));
        assertEquals(0, ExploreFog.rowOf(0));
        assertEquals(1, ExploreFog.rowOf(160));
        assertEquals(3, ExploreFog.rowOf(599));
        assertEquals(3, ExploreFog.rowOf(9999));
    }

    @Test
    void markRoomLightsWholeBlockAtOnce() {
        BitSet fog = new BitSet();
        // 房 2 [640,1280) = 列 4–7 × 4 行 = 16 格
        assertTrue(ExploreFog.markRoom(fog, WORLD_W, ROOMS.get(1)));
        assertEquals(16, ExploreFog.count(fog, WORLD_W));
        assertEquals(40, ExploreFog.percent(fog, WORLD_W));
        assertTrue(ExploreFog.isExplored(fog, 4, 0, 10));
        assertTrue(ExploreFog.isExplored(fog, 7, 3, 10));
        assertFalse(ExploreFog.isExplored(fog, 3, 0, 10), "房 1 未亮");
        assertFalse(ExploreFog.isExplored(fog, 8, 0, 10), "房 3 未亮");
        // 重复点亮同一房间：无新增
        assertFalse(ExploreFog.markRoom(fog, WORLD_W, ROOMS.get(1)));
        assertEquals(16, ExploreFog.count(fog, WORLD_W));
        // 空参数 / 越界房间安全返回 false
        assertFalse(ExploreFog.markRoom(null, WORLD_W, ROOMS.get(1)));
        assertFalse(ExploreFog.markRoom(fog, WORLD_W, null));
        assertFalse(ExploreFog.markRoom(fog, WORLD_W, new ExploreLevel.Room(1600, 160, "越界")));
    }

    @Test
    void markRoomAtReturnsNewlyRevealedRoomIndex() {
        BitSet fog = new BitSet();
        // 房 1 [0,640)：走到 0 点亮整块
        assertEquals(0, ExploreFog.markRoomAt(fog, WORLD_W, ROOMS, 0));
        assertEquals(16, ExploreFog.count(fog, WORLD_W));
        assertEquals(40, ExploreFog.percent(fog, WORLD_W));
        assertTrue(ExploreFog.isExplored(fog, 3, 3, 10));
        assertFalse(ExploreFog.isExplored(fog, 4, 0, 10));
        // 房 1 内任意位置再走：已亮返回 -1；边界 640 归房 2
        assertEquals(-1, ExploreFog.markRoomAt(fog, WORLD_W, ROOMS, 639));
        assertEquals(1, ExploreFog.markRoomAt(fog, WORLD_W, ROOMS, 640));
        assertEquals(32, ExploreFog.count(fog, WORLD_W));
        assertEquals(80, ExploreFog.percent(fog, WORLD_W));
        assertTrue(ExploreFog.isExplored(fog, 4, 0, 10));
        assertTrue(ExploreFog.isExplored(fog, 7, 3, 10));
        assertFalse(ExploreFog.isExplored(fog, 8, 0, 10));
        // 边界 1280 归房 3；走到最右 100%
        assertEquals(2, ExploreFog.markRoomAt(fog, WORLD_W, ROOMS, 1280));
        assertEquals(40, ExploreFog.count(fog, WORLD_W));
        assertEquals(100, ExploreFog.percent(fog, WORLD_W));
        assertTrue(ExploreFog.isExplored(fog, 8, 0, 10));
        assertTrue(ExploreFog.isExplored(fog, 9, 3, 10));
        assertEquals(-1, ExploreFog.markRoomAt(fog, WORLD_W, ROOMS, 1599), "房 3 已亮");
        // 越界
        assertEquals(-1, ExploreFog.markRoomAt(fog, WORLD_W, ROOMS, -1));
        assertEquals(-1, ExploreFog.markRoomAt(fog, WORLD_W, ROOMS, 1600));
        assertEquals(-1, ExploreFog.markRoomAt(fog, WORLD_W, ROOMS, 99999));
        assertEquals(-1, ExploreFog.markRoomAt(new BitSet(), WORLD_W, null, 100));
    }

    @Test
    void snapToRoomsFillsTouchedRoomOnlyWithoutSpreading() {
        BitSet fog = new BitSet();
        // 旧档只在房 3 的第 9 列第 1 行亮了一格 → 房 3 整块补齐（列 8–9 × 4 行 = 8 格），其余房间不扩散
        fog.set(ExploreFog.indexOf(9, 1, 10));
        assertTrue(ExploreFog.snapToRooms(fog, WORLD_W, ROOMS));
        assertEquals(8, ExploreFog.count(fog, WORLD_W));
        assertEquals(20, ExploreFog.percent(fog, WORLD_W));
        assertTrue(ExploreFog.isExplored(fog, 8, 0, 10));
        assertTrue(ExploreFog.isExplored(fog, 9, 3, 10));
        assertFalse(ExploreFog.isExplored(fog, 7, 0, 10), "不跨房间扩散到房 2");
        assertFalse(ExploreFog.isExplored(fog, 4, 0, 10));
        assertFalse(ExploreFog.snapToRooms(fog, WORLD_W, ROOMS), "已完整时无变化");

        // 半块房 2（只亮了 1 格）→ 补满 16 格；房 1 没沾到保持未亮
        fog.set(ExploreFog.indexOf(5, 2, 10));
        assertTrue(ExploreFog.snapToRooms(fog, WORLD_W, ROOMS));
        assertEquals(24, ExploreFog.count(fog, WORLD_W));
        assertEquals(60, ExploreFog.percent(fog, WORLD_W));
        assertTrue(ExploreFog.isExplored(fog, 4, 0, 10));
        assertTrue(ExploreFog.isExplored(fog, 7, 3, 10));
        assertFalse(ExploreFog.isExplored(fog, 0, 0, 10), "没沾到的房 1 保持未亮");

        // 空位图 / null 安全
        BitSet empty = new BitSet();
        assertFalse(ExploreFog.snapToRooms(empty, WORLD_W, ROOMS));
        assertEquals(0, ExploreFog.count(empty, WORLD_W));
        assertFalse(ExploreFog.snapToRooms(null, WORLD_W, ROOMS));
        assertFalse(ExploreFog.snapToRooms(empty, WORLD_W, null));
    }

    @Test
    void bitStringRoundTripsAndRejectsMalformedInput() {
        BitSet fog = new BitSet();
        // 点亮房 2、房 3：列 4–9 亮、列 0–3 灭
        assertTrue(ExploreFog.markRoom(fog, WORLD_W, ROOMS.get(1)));
        assertTrue(ExploreFog.markRoom(fog, WORLD_W, ROOMS.get(2)));
        String bits = ExploreFog.toBitString(fog, WORLD_W);
        assertEquals(40, bits.length());
        String rowPattern = "0000" + "111111";
        assertEquals(rowPattern.repeat(4), bits, "行优先：每行前 4 列 0、后 6 列 1");
        BitSet back = ExploreFog.fromBitString(bits, 10, 4);
        assertEquals(fog, back);

        assertEquals("0", ExploreFog.toBitString(new BitSet(), 800).substring(0, 1));
        assertEquals(20, ExploreFog.toBitString(new BitSet(), 800).length());

        assertThrows(IllegalArgumentException.class, () -> ExploreFog.fromBitString(null, 10, 4));
        assertThrows(IllegalArgumentException.class, () -> ExploreFog.fromBitString("0101", 10, 4));
        assertThrows(IllegalArgumentException.class, () -> ExploreFog.fromBitString("2".repeat(40), 10, 4));
        assertThrows(IllegalArgumentException.class, () -> ExploreFog.fromBitString("0".repeat(40), 0, 4));
    }

    @Test
    void trimAndCountIgnoreOutOfRangeBits() {
        BitSet fog = new BitSet();
        fog.set(0);
        fog.set(39);
        fog.set(55); // 超出 40 格
        ExploreFog.trim(fog, 1600);
        assertEquals(40, fog.length());
        assertTrue(fog.get(39));
        assertFalse(fog.get(55));
        assertEquals(2, ExploreFog.count(fog, 1600));

        // 只统计当前格网范围内，越界位不影响百分比
        BitSet raw = new BitSet();
        raw.set(0, 100);
        assertEquals(40, ExploreFog.count(raw, 1600));
        assertEquals(100, ExploreFog.percent(raw, 1600));
    }
}
