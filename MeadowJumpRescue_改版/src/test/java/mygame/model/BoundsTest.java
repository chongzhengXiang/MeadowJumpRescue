package mygame.model;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

/**
 * Bounds 碰撞盒测试：无窗口、无 AWT，可直接 headless 运行。
 */
class BoundsTest {

    private static final Bounds FIXED = new Bounds(100, 100, 36, 36);

    @Test
    void overlapping() {
        assertTrue(FIXED.intersects(new Bounds(120, 120, 36, 36)));
    }

    @Test
    void touchingEdgesAreNotIntersecting() {
        assertFalse(FIXED.intersects(new Bounds(136, 100, 36, 36)));
        assertFalse(FIXED.intersects(new Bounds(100, 136, 36, 36)));
    }

    @ParameterizedTest
    @CsvSource({
            "100, 100, true", "135, 100, true", "136, 100, false",
            "64, 100, false", "65, 100, true", "136, 136, false"
    })
    void boundaryTable(int x, int y, boolean expected) {
        assertEquals(expected, FIXED.intersects(new Bounds(x, y, 36, 36)));
    }

    @Test
    void containsUsesHalfOpenInterval() {
        assertTrue(FIXED.contains(100, 100));
        assertTrue(FIXED.contains(135, 135));
        assertFalse(FIXED.contains(136, 100));
        assertFalse(FIXED.contains(100, 136));
    }
}
