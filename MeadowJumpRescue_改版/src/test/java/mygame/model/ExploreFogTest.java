package mygame.model;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.BitSet;
import org.junit.jupiter.api.Test;

/**
 * 探索迷雾格网模型测试：格网尺寸、坐标归格、视野点亮、百分比、位串编解码与裁剪。
 */
class ExploreFogTest {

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
    void markVisibleLightsViewportAndPlayerCellOnly() {
        BitSet fog = new BitSet();
        // 初始相机在 0：视野 [0, 800) 覆盖 0~4 列共 5 列 × 4 行 = 20 格
        assertTrue(ExploreFog.markVisible(fog, 1600, 0, 60, 500));
        assertEquals(20, ExploreFog.count(fog, 1600));
        assertEquals(50, ExploreFog.percent(fog, 1600));
        assertTrue(ExploreFog.isExplored(fog, 0, 0, 10));
        assertTrue(ExploreFog.isExplored(fog, 4, 3, 10));
        assertFalse(ExploreFog.isExplored(fog, 5, 0, 10));
        assertFalse(ExploreFog.isExplored(fog, 9, 3, 10));
        // 重复点亮同一区域：无变化
        assertFalse(ExploreFog.markVisible(fog, 1600, 0, 300, 200));
        assertEquals(20, ExploreFog.count(fog, 1600));

        // 相机滚到最右 camX = 800：视野 [800, 1600) 覆盖 5~9 列 → 全部 40 格 100%
        assertTrue(ExploreFog.markVisible(fog, 1600, 800, 1500, 500));
        assertEquals(40, ExploreFog.count(fog, 1600));
        assertEquals(100, ExploreFog.percent(fog, 1600));
    }

    @Test
    void playerOutsideViewportStillLightsItsOwnCell() {
        BitSet fog = new BitSet();
        // 视野 [0,800) 点亮 0~4 列，另外把玩家放到第 9 列第 1 行（世界 y=200）再额外点亮一格
        assertTrue(ExploreFog.markVisible(fog, 1600, 0, 1500, 200));
        assertEquals(21, ExploreFog.count(fog, 1600));
        assertTrue(ExploreFog.isExplored(fog, 9, 1, 10));
        assertEquals(52, ExploreFog.percent(fog, 1600), "21/40 向下取整为 52%");
    }

    @Test
    void bitStringRoundTripsAndRejectsMalformedInput() {
        BitSet fog = new BitSet();
        ExploreFog.markVisible(fog, 1600, 800, 1500, 500);
        String bits = ExploreFog.toBitString(fog, 1600);
        assertEquals(40, bits.length());
        String rowPattern = "00000" + "11111";
        assertEquals(rowPattern.repeat(4), bits, "行优先：每行前 5 列 0、后 5 列 1");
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
