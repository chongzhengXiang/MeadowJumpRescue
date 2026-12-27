package mygame.model;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

/** 5 关表与表 6-1 逐关参数、表 6-1 基本约束。 */
class StageSpecTest {

    @Test
    void stage1MatchesTable() {
        StageSpec s = LevelCatalog.stage(1);
        assertEquals(1, s.number());
        assertEquals("草坪启程", s.name());
        assertEquals(1, s.layoutId());
        assertEquals(StageGoal.COLLECT_COINS, s.goal());
        assertEquals(6, s.goalCount());
        assertEquals(45, s.timeLimitSeconds());
        assertEquals(3, s.lives());
        assertEquals(8, s.coinStarMin());
        assertEquals(10, s.coinTotal());
        assertEquals(2, s.quotaTotal());
        assertEquals(2, s.quotaOf(EnemyKind.TURTLE));
        assertEquals(0, s.quotaOf(EnemyKind.BAT));
        assertEquals(2, s.maxOnScreen());
        assertEquals(8000, s.spawnIntervalMs());
        assertEquals(1.0, s.speedScale(), 1e-9);
        assertEquals(0, s.ballCount());
        assertEquals("吃到 6 枚金币", s.goalText());
        assertEquals("金币 3/6", s.progressText(3, 0));
    }

    @Test
    void stage2MatchesTable() {
        StageSpec s = LevelCatalog.stage(2);
        assertEquals("夜空蝠影", s.name());
        assertEquals(2, s.layoutId());
        assertEquals(8, s.goalCount());
        assertEquals(45, s.timeLimitSeconds());
        assertEquals(10, s.coinStarMin());
        assertEquals(12, s.coinTotal());
        assertEquals(4, s.quotaTotal());
        assertEquals(3, s.quotaOf(EnemyKind.BAT));
        assertEquals(1, s.quotaOf(EnemyKind.TURTLE));
        assertEquals(3, s.maxOnScreen());
        assertEquals(6000, s.spawnIntervalMs());
        assertEquals(0, s.ballCount());
    }

    @Test
    void stage3MatchesTable() {
        StageSpec s = LevelCatalog.stage(3);
        assertEquals("黏黏草地", s.name());
        assertEquals(StageGoal.STOMP_ENEMIES, s.goal());
        assertEquals(4, s.goalCount());
        assertEquals(50, s.timeLimitSeconds());
        assertEquals(6, s.coinStarMin());
        assertEquals(8, s.coinTotal());
        assertEquals(5, s.quotaTotal());
        assertEquals(3, s.quotaOf(EnemyKind.SLIME));
        assertEquals(2, s.quotaOf(EnemyKind.TURTLE));
        assertEquals(4, s.maxOnScreen());
        assertEquals(5000, s.spawnIntervalMs());
        assertEquals(0, s.ballCount());
        assertEquals("踩敌 2/4", s.progressText(0, 2));
        assertEquals("踩死 4 只敌人", s.goalText());
    }

    @Test
    void stage4MatchesTable() {
        StageSpec s = LevelCatalog.stage(4);
        assertEquals("荆棘通道", s.name());
        assertEquals(3, s.layoutId());
        assertEquals(10, s.goalCount());
        assertEquals(50, s.timeLimitSeconds());
        assertEquals(12, s.coinStarMin());
        assertEquals(14, s.coinTotal());
        assertEquals(2, s.quotaTotal());
        assertEquals(2, s.quotaOf(EnemyKind.HEDGEHOG));
        assertEquals(2, s.maxOnScreen());
        assertEquals(8000, s.spawnIntervalMs());
        assertEquals(1, s.ballCount());
    }

    @Test
    void stage5MatchesTable() {
        StageSpec s = LevelCatalog.stage(5);
        assertEquals("终章冲刺", s.name());
        assertEquals(5, s.layoutId());
        assertEquals(12, s.goalCount());
        assertEquals(60, s.timeLimitSeconds());
        assertEquals(14, s.coinStarMin());
        assertEquals(16, s.coinTotal());
        assertEquals(8, s.quotaTotal());
        assertEquals(2, s.quotaOf(EnemyKind.BAT));
        assertEquals(2, s.quotaOf(EnemyKind.TURTLE));
        assertEquals(2, s.quotaOf(EnemyKind.SLIME));
        assertEquals(2, s.quotaOf(EnemyKind.HEDGEHOG));
        assertEquals(6, s.maxOnScreen());
        assertEquals(4000, s.spawnIntervalMs());
        assertEquals(1.2, s.speedScale(), 1e-9);
        assertEquals(1, s.ballCount());
    }

    @Test
    void everyStageCoinsCoverGoalAndCoinStar() {
        for (StageSpec s : LevelCatalog.stages()) {
            assertTrue(s.coinTotal() >= s.coinStarMin() + 2,
                    "stage " + s.number() + " 金币总投放须 ≥ coinStarMin + 2");
            assertTrue(s.coinTotal() >= s.goalCount(),
                    "stage " + s.number() + " 金币总量须够完成金币目标");
            if (s.goal() == StageGoal.STOMP_ENEMIES) {
                assertTrue(s.quotaTotal() >= s.goalCount(), "踩怪目标不能超过敌人配额");
            }
            // 至少 1 只敌人且同屏上限 ≤ 配额总数
            assertTrue(s.quotaTotal() >= 1);
            assertTrue(s.maxOnScreen() <= s.quotaTotal());
            // 至少 1 只可踩敌人（若有踩踏目标）
            if (s.goal() == StageGoal.STOMP_ENEMIES) {
                int stompable = s.quotaOf(EnemyKind.BAT) + s.quotaOf(EnemyKind.TURTLE)
                        + s.quotaOf(EnemyKind.SLIME);
                assertTrue(stompable >= s.goalCount(), "可踩敌人总数须够达成踩踏目标");
            }
        }
    }

    @Test
    void quotaMapIsUnmodifiable() {
        StageSpec s = LevelCatalog.stage(1);
        assertThrows(UnsupportedOperationException.class, () -> s.quota().put(EnemyKind.BAT, 9));
        assertThrows(UnsupportedOperationException.class, () -> s.quota().clear());
    }

    @Test
    void invalidStageNumbersAreRejected() {
        assertThrows(IllegalArgumentException.class, () -> LevelCatalog.stage(0));
        assertThrows(IllegalArgumentException.class, () -> LevelCatalog.stage(6));
    }

    @Test
    void invalidSpecIsRejected() {
        assertThrows(IllegalArgumentException.class, () -> new StageSpec(0, "x", 1,
                StageGoal.COLLECT_COINS, 1, 30, 3, 0, 5, java.util.Map.of(), 1, 1000, 1.0, 0));
        assertThrows(IllegalArgumentException.class, () -> new StageSpec(1, " ", 1,
                StageGoal.COLLECT_COINS, 1, 30, 3, 0, 5, java.util.Map.of(), 1, 1000, 1.0, 0));
    }
}
