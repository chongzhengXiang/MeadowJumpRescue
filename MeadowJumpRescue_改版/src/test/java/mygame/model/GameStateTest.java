package mygame.model;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

/** GameState 改版后的规则容器测试：模式驱动、计分、达标、结算闩锁与重置。 */
class GameStateTest {

    private static void advanceFrames(GameState s, int frames) {
        for (int i = 0; i < frames; i++) {
            s.tick(GameConfig.FRAME_MS);
        }
    }

    @Test
    void allCoinsCollectedIsLevelOnlyAndRequiresStageTotal() {
        GameState s = new GameState(GameMode.LEVELS, LevelCatalog.stage(1));
        assertFalse(s.allCoinsCollected(), "开局未收满");
        for (int i = 0; i < 9; i++) {
            s.collectCoin(new Coin(0, 0));
        }
        assertFalse(s.allCoinsCollected());
        s.collectCoin(new Coin(0, 0));
        assertTrue(s.allCoinsCollected(), "第 1 关共 10 枚，收满即 true");

        GameState timed = new GameState(GameMode.TIMED, null);
        for (int i = 0; i < 20; i++) {
            timed.collectCoin(new Coin(0, 0));
        }
        assertFalse(timed.allCoinsCollected(), "非关卡模式恒为 false");
    }

    @Test
    void timedCountdownEndsAtExactly1800Frames() {
        GameState s = new GameState(GameMode.TIMED, null);
        assertEquals(0, s.getLives(), "限时模式没有爱心");
        assertFalse(s.isOutOfLives());
        advanceFrames(s, 1799);
        assertFalse(s.isTimeUp(), "1799 帧尚未到 30s");
        assertTrue(s.getRemainingMs() > 0);
        s.tick(GameConfig.FRAME_MS);
        assertTrue(s.isTimeUp(), "第 1800 帧时间耗尽");
        assertEquals(0.0, s.getRemainingMs(), 1e-6);
        assertEquals(0.0, s.getRemainingMs(), 0.001);
    }

    @Test
    void survivalAccumulatesElapsedAndLivesDrain() {
        GameState s = new GameState(GameMode.SURVIVAL, null);
        assertEquals(3, s.getLives());
        advanceFrames(s, 600); // 10 秒
        assertEquals(10_000.0, s.getElapsedMs(), 0.01);
        assertFalse(s.isTimeUp());
        s.loseLife();
        s.loseLife();
        assertFalse(s.isOutOfLives());
        assertEquals(1, s.getLives());
        s.loseLife();
        assertTrue(s.isOutOfLives());
        s.loseLife(); // 不会扣成负数
        assertEquals(0, s.getLives());
    }

    @Test
    void endlessHasNoRoundTimerButLogicalClockAdvances() {
        GameState s = new GameState(GameMode.ENDLESS, null);
        advanceFrames(s, 5000);
        assertEquals(0.0, s.getElapsedMs(), 1e-9, "无限模式不计回合时间");
        assertTrue(s.getLogicalMs() > 80_000, "逻辑时钟仍推进（供敌人寿命使用）");
        assertFalse(s.isTimeUp());
        assertEquals(0.0, s.getRemainingMs(), 1e-9);
    }

    @Test
    void collectCoinScoresCountsAndMarksForRemoval() {
        GameState s = new GameState(GameMode.TIMED, null);
        Coin c = new Coin(10, 10);
        s.add(c);
        s.collectCoin(c);
        assertFalse(c.alive);
        assertEquals(1, s.getCoins());
        assertEquals(GameConfig.PEARL_POINTS, s.getScore());
        assertEquals(1, s.getPearlsCollected());
        s.collectCoin(c); // 重复收集不重复计分
        assertEquals(1, s.getCoins());
        assertEquals(GameConfig.PEARL_POINTS, s.getScore());
        s.removeDead();
        assertTrue(s.sprites().isEmpty());
    }

    @Test
    void stompBatKillsScoresAndCounts() {
        GameState s = new GameState(GameMode.TIMED, null);
        Bat bat = new Bat(100, 100, 1);
        s.add(bat);
        assertTrue(s.stomp(bat));
        assertFalse(bat.alive, "蝙蝠踩中即死");
        assertEquals(GameConfig.STOMP_POINTS, s.getScore());
        assertEquals(1, s.getStomps());
        // 已死亡后不能再踩
        assertFalse(s.stomp(bat));
        assertEquals(1, s.getStomps());
    }

    @Test
    void stompTurtleEntersShellAndCannotBeStompedTwice() {
        GameState s = new GameState(GameMode.LEVELS, LevelCatalog.stage(3));
        Turtle t = new Turtle(100, 500, 1);
        s.add(t);
        assertTrue(s.stomp(t));
        assertTrue(t.isShell());
        assertTrue(t.alive, "缩壳期间仍存活（播放死亡动画）");
        assertEquals(1, s.getStomps());
        assertEquals(10, s.getScore());
        // 缩壳期间不参与踩踏、不重复计分
        assertFalse(s.stomp(t));
        assertTrue(s.stomp(t) == false);
        assertEquals(1, s.getStomps());
        assertEquals(10, s.getScore());
    }

    @Test
    void hedgehogCannotBeStomped() {
        GameState s = new GameState(GameMode.LEVELS, LevelCatalog.stage(4));
        Hedgehog h = new Hedgehog(100, 500, 1);
        s.add(h);
        assertFalse(s.stomp(h));
        assertTrue(h.alive);
        assertEquals(0, s.getScore());
        assertEquals(0, s.getStomps());
    }

    @Test
    void levelTargetReachedLatchesOnSixthCoin() {
        GameState s = new GameState(GameMode.LEVELS, LevelCatalog.stage(1));
        assertEquals("草坪启程", s.stage().name());
        for (int i = 0; i < 5; i++) {
            s.collectCoin(new Coin(10 + i, 10));
        }
        assertFalse(s.hasTargetReached());
        assertFalse(s.isTargetMet());
        s.tick(GameConfig.FRAME_MS);
        long frame = s.getFrameIndex();
        s.collectCoin(new Coin(99, 10));
        assertTrue(s.isTargetMet());
        assertTrue(s.hasTargetReached());
        assertEquals(frame, s.getTargetReachedFrame());
    }

    @Test
    void levelStompGoalCountsStomps() {
        GameState s = new GameState(GameMode.LEVELS, LevelCatalog.stage(3));
        for (int i = 0; i < 4; i++) {
            assertTrue(s.stomp(new Slime(10, 10, new java.util.Random(1))));
        }
        assertTrue(s.hasTargetReached());
        assertEquals(40, s.getScore());
        assertEquals(4, s.getStomps());
    }

    @Test
    void finishIsLatchedToFirstResult() {
        GameState s = new GameState(GameMode.LEVELS, LevelCatalog.stage(1));
        assertFalse(s.isGameOver());
        assertTrue(s.finish(GameState.Outcome.CLEARED));
        assertTrue(s.isGameOver());
        assertTrue(s.isStageCleared());
        assertFalse(s.isFailed());
        assertFalse(s.finish(GameState.Outcome.FAILED), "第二次结算无效");
        assertTrue(s.isStageCleared());
        assertFalse(s.isFailed());
        assertFalse(s.finish(GameState.Outcome.NONE));
    }

    @Test
    void resetRestoresModeInitialValues() {
        GameState s = new GameState(GameMode.LEVELS, LevelCatalog.stage(2));
        s.add(new Coin(1, 1));
        s.collectCoin(s.sprites().get(0) instanceof Coin c ? c : null);
        s.loseLife();
        advanceFrames(s, 100);
        s.finish(GameState.Outcome.CLEARED);
        s.reset();
        assertEquals(0, s.getCoins());
        assertEquals(0, s.getScore());
        assertEquals(0, s.getStomps());
        assertEquals(3, s.getLives());
        assertEquals(0.0, s.getElapsedMs(), 1e-9);
        assertEquals(0, s.getFrameIndex());
        assertEquals(GameState.Outcome.NONE, s.getOutcome());
        assertFalse(s.hasTargetReached());
        assertTrue(s.sprites().isEmpty());
        assertFalse(s.isGameOver());
    }

    @Test
    void resetForTimedKeepsZeroLives() {
        GameState s = new GameState(GameMode.TIMED, null);
        s.addScore(50);
        advanceFrames(s, 1800);
        s.finish(GameState.Outcome.CLEARED);
        s.reset();
        assertEquals(0, s.getScore());
        assertEquals(0, s.getLives());
        assertFalse(s.isTimeUp());
        assertEquals(30_000.0, s.getRemainingMs(), 0.01);
    }

    @Test
    void endRequestIsOneShot() {
        GameState s = new GameState(GameMode.ENDLESS, null);
        assertFalse(s.takeEndRequest());
        s.requestEnd();
        assertTrue(s.takeEndRequest());
        assertFalse(s.takeEndRequest());
    }

    @Test
    void liveEnemyCountExcludesShellAndDeadButIncludesWarning() {
        GameState s = new GameState(GameMode.LEVELS, LevelCatalog.stage(3));
        Turtle t = new Turtle(10, 10, 1);
        Turtle warning = new Turtle(100, 10, 1);
        warning.spawned = false;
        warning.warningFrames = 36;
        Bat dead = new Bat(200, 100, 1);
        dead.alive = false;
        s.add(t);
        s.add(warning);
        s.add(dead);
        assertEquals(2, s.liveEnemyCount());
        s.stomp(t); // 缩壳：不占同屏上限
        assertEquals(1, s.liveEnemyCount());
    }

    @Test
    void scoreNeverGoesNegativeAndLivesNeverNegative() {
        GameState s = new GameState(GameMode.SURVIVAL, null);
        s.addScore(-50);
        assertEquals(0, s.getScore());
        for (int i = 0; i < 10; i++) {
            s.loseLife();
        }
        assertEquals(0, s.getLives());
    }

    @Test
    void addRejectsNullAndLevelsRequiresStage() {
        GameState s = new GameState(GameMode.TIMED, null);
        assertThrows(IllegalArgumentException.class, () -> s.add(null));
        assertThrows(IllegalArgumentException.class, () -> new GameState(GameMode.LEVELS, null));
        assertThrows(IllegalArgumentException.class, () -> new GameState(null, null));
    }

    @Test
    void clampUsesSpriteOwnSize() {
        GameState s = new GameState(GameMode.TIMED, null);
        Player p = new Player(10, 10);
        p.x = -20;
        p.y = -10;
        p.vy = -5;
        s.clampToWorld(p);
        assertEquals(0, p.x);
        assertEquals(0, p.y);
        assertEquals(0, p.vy);

        p.x = GameConfig.WORLD_WIDTH;
        p.y = GameConfig.GROUND_TOP;
        s.clampToWorld(p);
        assertEquals(GameConfig.WORLD_WIDTH - p.width, p.x);
        assertEquals(GameConfig.GROUND_TOP - p.height, p.y);
        assertTrue(p.onGround);
    }

    @Test
    void updateMovesSpritesWithoutAWindow() {
        GameState s = new GameState(GameMode.TIMED, null);
        Ball ball = new Ball(100, 100, 3, 0, 0xFF0000, GameConfig.WORLD_WIDTH, GameConfig.WORLD_HEIGHT);
        s.add(ball);
        s.update(1.0);
        assertEquals(103, ball.x);
    }
}
