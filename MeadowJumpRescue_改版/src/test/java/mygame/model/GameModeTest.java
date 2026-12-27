package mygame.model;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

/** 四模式字段与碰敌策略（表 1、表 6、表 8、二（四)）。 */
class GameModeTest {

    @Test
    void timedModeFields() {
        GameMode m = GameMode.TIMED;
        assertEquals("限时模式", m.displayName());
        assertEquals(30, m.roundSeconds());
        assertEquals(0, m.initialLives());
        assertEquals(ContactPolicy.KNOCKBACK, m.contactPolicy());
        assertEquals("record-timed.txt", m.recordFile());
        assertTrue(m.hasCountdown());
        assertFalse(m.hasLives());
        assertFalse(m.isLevelMode());
        assertEquals(4, m.maxEnemies());
        assertEquals(3200, m.spawnIntervalMs());
        assertEquals(1, m.ballCount());
        assertArrayEquals(new int[]{3, 2, 1, 1}, m.weights());
    }

    @Test
    void survivalModeFields() {
        GameMode m = GameMode.SURVIVAL;
        assertEquals(0, m.roundSeconds());
        assertEquals(3, m.initialLives());
        assertEquals(ContactPolicy.DRAIN_RESPAWN, m.contactPolicy());
        assertEquals("record-survival.txt", m.recordFile());
        assertFalse(m.hasCountdown());
        assertTrue(m.hasLives());
        assertEquals(6, m.maxEnemies());
        assertEquals(2600, m.spawnIntervalMs());
        assertEquals(1, m.ballCount());
        assertArrayEquals(new int[]{2, 2, 2, 1}, m.weights());
    }

    @Test
    void endlessModeFields() {
        GameMode m = GameMode.ENDLESS;
        assertFalse(m.hasCountdown());
        assertFalse(m.hasLives());
        assertEquals(ContactPolicy.KNOCKBACK, m.contactPolicy());
        assertEquals("record-endless.txt", m.recordFile());
        assertEquals(8, m.maxEnemies());
        assertEquals(8000, m.spawnIntervalMs());
        assertEquals(2, m.ballCount());
        assertArrayEquals(new int[]{2, 2, 2, 1}, m.weights());
    }

    @Test
    void levelsModeFields() {
        GameMode m = GameMode.LEVELS;
        assertTrue(m.isLevelMode());
        assertEquals(3, m.initialLives());
        assertEquals(ContactPolicy.DRAIN_IN_PLACE, m.contactPolicy());
        assertEquals("progress-levels.txt", m.recordFile());
        assertFalse(m.hasCountdown());
        assertTrue(m.hasLives(), "关卡模式每关有 3 颗心");
    }

    @Test
    void contactPolicyHasThreeValues() {
        assertEquals(3, ContactPolicy.values().length);
        assertEquals(ContactPolicy.KNOCKBACK, ContactPolicy.valueOf("KNOCKBACK"));
        assertEquals(ContactPolicy.DRAIN_RESPAWN, ContactPolicy.valueOf("DRAIN_RESPAWN"));
        assertEquals(ContactPolicy.DRAIN_IN_PLACE, ContactPolicy.valueOf("DRAIN_IN_PLACE"));
    }

    @Test
    void weightLookupMatchesTable() {
        assertEquals(3, GameMode.TIMED.weightOf(EnemyKind.BAT));
        assertEquals(2, GameMode.TIMED.weightOf(EnemyKind.TURTLE));
        assertEquals(1, GameMode.TIMED.weightOf(EnemyKind.SLIME));
        assertEquals(1, GameMode.TIMED.weightOf(EnemyKind.HEDGEHOG));
        assertTrue(EnemyKind.HEDGEHOG.stompable() == false);
        assertTrue(EnemyKind.BAT.stompable());
        assertTrue(EnemyKind.TURTLE.stompable());
        assertTrue(EnemyKind.SLIME.stompable());
    }
}
