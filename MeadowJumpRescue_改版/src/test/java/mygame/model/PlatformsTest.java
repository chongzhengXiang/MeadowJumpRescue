package mygame.model;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;

import org.junit.jupiter.api.Test;

/** 单向平台落地四条件与地面 / 支撑判定。 */
class PlatformsTest {

    private static final List<GameConfig.Platform> PLATFORMS =
            List.of(new GameConfig.Platform(100, 400, 160, 16));

    private static class Probe extends Sprite {
        Probe(int x, int y, int w, int h) {
            super(x, y, w, h);
        }

        @Override
        public void update(double delta) {
        }
    }

    private static Probe fallingAt(int x, int prevY, int y, int vy) {
        Probe s = new Probe(x, y, 32, 48);
        s.prevY = prevY;
        s.vy = vy;
        s.onGround = false;
        return s;
    }

    @Test
    void landsExactlyWhenAllFourConditionsHold() {
        // 水平相交：x 120..152 与 100..260 重叠
        // 上一帧脚底 448 <= 400？不，脚底 = prevY + 48；要 prevFoot<=400 需 prevY<=352
        // 当前脚底 >= 400 需 y >= 352
        Probe s = fallingAt(120, 350, 354, 4);
        assertTrue(Platforms.landOnPlatform(s, PLATFORMS));
        assertEquals(400 - 48, s.y);
        assertEquals(0, s.vy);
        assertTrue(s.onGround);
    }

    @Test
    void edgeEqualityQualifies() {
        // prevFoot 恰好等于平台顶（<= 成立），当前脚底恰好等于平台顶（>= 成立）
        Probe s = fallingAt(120, 352, 352, 0);
        assertTrue(Platforms.landOnPlatform(s, PLATFORMS));
        assertEquals(352, s.y);
        assertTrue(s.onGround);
    }

    @Test
    void movingUpwardPassesThrough() {
        Probe s = fallingAt(120, 360, 356, -4);
        assertFalse(Platforms.landOnPlatform(s, PLATFORMS));
        assertEquals(356, s.y);
        assertFalse(s.onGround);
    }

    @Test
    void alreadyBelowPlatformDoesNotSnap() {
        // 上一帧脚底已高于平台顶（在平台下方），不能吸附
        Probe s = fallingAt(120, 360, 362, 2);
        assertFalse(Platforms.landOnPlatform(s, PLATFORMS));
        assertEquals(362, s.y);
    }

    @Test
    void horizontalMissDoesNotLand() {
        // x=260..292 不与 100..260 相交（左闭右开，恰好相接不算）
        Probe s = fallingAt(260, 350, 354, 4);
        assertFalse(Platforms.landOnPlatform(s, PLATFORMS));
        assertEquals(354, s.y);
        // 左侧也同理
        Probe left = fallingAt(68, 350, 354, 4);
        assertFalse(Platforms.landOnPlatform(left, PLATFORMS));
    }

    @Test
    void notYetReachedPlatformDoesNotLand() {
        // 当前脚底 398 < 400
        Probe s = fallingAt(120, 348, 350, 4);
        assertFalse(Platforms.landOnPlatform(s, PLATFORMS));
        assertEquals(350, s.y);
    }

    @Test
    void resolveVerticalFallsBackToGround() {
        Probe s = fallingAt(120, 500, 505, 5);
        Platforms.resolveVertical(s, PLATFORMS);
        assertEquals(GameConfig.GROUND_TOP - 48, s.y);
        assertEquals(0, s.vy);
        assertTrue(s.onGround);
    }

    @Test
    void walkingOffPlatformStartsFalling() {
        // 站在平台顶、脚底 400；水平走出平台右边缘
        Probe s = new Probe(258, 400 - 48, 32, 48); // x 258..290，仅与平台 100..260 相交 2px
        s.prevY = s.y;
        s.vy = 0;
        s.onGround = true;
        assertTrue(Platforms.supportedAt(s, PLATFORMS));
        s.x = 259; // x 259..291，仍相交 1px
        assertTrue(Platforms.supportedAt(s, PLATFORMS));
        s.x = 260; // 完全离开平台
        assertFalse(Platforms.supportedAt(s, PLATFORMS));
        Platforms.resolveVertical(s, PLATFORMS);
        assertFalse(s.onGround, "走出平台边缘应开始下落");
    }

    @Test
    void standingStillOnPlatformStaysGrounded() {
        Probe s = new Probe(120, 400 - 48, 32, 48);
        s.prevY = s.y;
        s.vy = 0;
        s.onGround = true;
        Platforms.resolveVertical(s, PLATFORMS);
        assertTrue(s.onGround);
        assertEquals(352, s.y);
    }

    @Test
    void supportedPointAtKnowsGroundPlatformsAndAir() {
        assertTrue(Platforms.supportedPointAt(10, GameConfig.GROUND_TOP, PLATFORMS));
        assertTrue(Platforms.supportedPointAt(100, 400, PLATFORMS));
        assertTrue(Platforms.supportedPointAt(259, 400, PLATFORMS));
        assertFalse(Platforms.supportedPointAt(260, 400, PLATFORMS));
        assertFalse(Platforms.supportedPointAt(100, 399, PLATFORMS));
        assertFalse(Platforms.supportedPointAt(100, 200, PLATFORMS));
    }
}
