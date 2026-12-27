package mygame.model;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.EnumMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.Set;
import java.util.concurrent.BlockingQueue;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.atomic.AtomicInteger;

import org.junit.jupiter.api.Test;

/** 敌人种类、落点规则、配额消耗与无限模式间隔曲线（表 5、表 6、表 6-1）。 */
class EnemySpawnerTest {

    private static EnemySpawner levelSpawner(StageSpec spec, SpawnQuota quota, BlockingQueue<Enemy> q,
                                             AtomicInteger live, List<GameConfig.Platform> platforms, long seed) {
        return new EnemySpawner(q, live::get, spec, quota, platforms, () -> 0L, new Random(seed));
    }

    @Test
    void batOnlySpawnsInAirBand() {
        BlockingQueue<Enemy> q = new LinkedBlockingQueue<>();
        EnemySpawner spawner = levelSpawner(LevelCatalog.stage(2), new SpawnQuota(), q, new AtomicInteger(0),
                LevelCatalog.platformsFor(2), 7L);
        for (int i = 0; i < 200; i++) {
            Enemy e = spawner.create(EnemyKind.BAT);
            assertEquals(EnemyKind.BAT, e.kind);
            assertEquals(32, e.width);
            assertEquals(20, e.height);
            assertTrue(e.y >= GameConfig.BAT_BAND_TOP + GameConfig.BAT_SINE_AMPLITUDE,
                    "bat y must stay inside band: " + e.y);
            assertTrue(e.y + e.height <= GameConfig.BAT_BAND_BOTTOM - GameConfig.BAT_SINE_AMPLITUDE,
                    "bat y must stay inside band: " + e.y);
            assertTrue(e.x >= 0 && e.x + e.width <= GameConfig.WORLD_WIDTH);
            assertFalse(e.usesGravity());
        }
    }

    @Test
    void batTrajectoriesAreRandomizedWithinReachableBand() {
        // 飞行带顶 435 = 地面 540 − 玩家高 48 − 地面起跳最大上升 105（脚底最高点），保证可踩到
        int jumpRise = 105;
        assertTrue(GameConfig.BAT_BAND_TOP >= GameConfig.GROUND_TOP - GameConfig.PLAYER_HEIGHT - jumpRise,
                "蝙蝠最高位置不得高于玩家从地面起跳能到达的高度");
        BlockingQueue<Enemy> q = new LinkedBlockingQueue<>();
        EnemySpawner spawner = levelSpawner(LevelCatalog.stage(2), new SpawnQuota(), q, new AtomicInteger(0),
                LevelCatalog.platformsFor(2), 21L);
        Set<Integer> baseYs = new HashSet<>();
        Set<Integer> amplitudes = new HashSet<>();
        Set<Integer> periods = new HashSet<>();
        for (int i = 0; i < 120; i++) {
            Bat bat = (Bat) spawner.create(EnemyKind.BAT);
            assertTrue(bat.amplitude() >= GameConfig.BAT_SINE_AMPLITUDE_MIN
                    && bat.amplitude() <= GameConfig.BAT_SINE_AMPLITUDE, "振幅在 6–10");
            assertTrue(bat.periodFrames() >= GameConfig.BAT_SINE_PERIOD_MIN
                    && bat.periodFrames() <= GameConfig.BAT_SINE_PERIOD_MAX, "周期在 56–96");
            baseYs.add(bat.baseY());
            amplitudes.add(bat.amplitude());
            periods.add(bat.periodFrames());
            bat.spawned = true;
            for (int f = 0; f < 240; f++) {
                bat.update(1.0);
                assertTrue(bat.y >= GameConfig.BAT_BAND_TOP,
                        "整条轨迹不高于玩家可达高度: y=" + bat.y);
                assertTrue(bat.y + bat.height <= GameConfig.BAT_BAND_BOTTOM,
                        "整条轨迹不入地: bottom=" + (bat.y + bat.height));
            }
        }
        assertTrue(baseYs.size() > 5, "中心高度随机分散: " + baseYs.size());
        assertTrue(amplitudes.size() >= 3, "振幅随机: " + amplitudes);
        assertTrue(periods.size() >= 5, "周期随机: " + periods);
    }

    @Test
    void batCapPreventsSelectingMoreBatsButKeepsOtherKinds() {
        BlockingQueue<Enemy> q = new LinkedBlockingQueue<>();
        AtomicInteger bats = new AtomicInteger(GameConfig.MAX_BATS_ON_SCREEN);
        EnemySpawner spawner = new EnemySpawner(q, () -> 0, bats::get, GameMode.TIMED,
                LevelCatalog.platformsFor(1), () -> 0L, new Random(4));
        for (int i = 0; i < 200; i++) {
            assertTrue(spawner.spawnIfRoom());
        }
        for (Enemy e : q) {
            assertTrue(e.kind != EnemyKind.BAT, "蝙蝠满额时不再选蝙蝠");
        }
        // 上限腾出后可以再次选到蝙蝠
        q.clear();
        bats.set(0);
        for (int i = 0; i < 100; i++) {
            assertTrue(spawner.spawnIfRoom());
        }
        assertTrue(q.stream().anyMatch(e -> e.kind == EnemyKind.BAT), "腾出上限后重新刷出蝙蝠");
    }

    @Test
    void levelBatQuotaIsHeldBackWhileBatCapIsFull() {
        StageSpec stage2 = LevelCatalog.stage(2); // 蝙蝠×3、乌龟×1
        SpawnQuota quota = new SpawnQuota(stage2.quota());
        BlockingQueue<Enemy> q = new LinkedBlockingQueue<>();
        EnemySpawner spawner = new EnemySpawner(q, () -> 0, () -> GameConfig.MAX_BATS_ON_SCREEN,
                stage2, quota, LevelCatalog.platformsFor(2), () -> 0L, new Random(5));
        assertTrue(spawner.spawnOne(), "蝙蝠满额时先刷非蝙蝠配额");
        assertEquals(EnemyKind.TURTLE, q.peek().kind);
        assertFalse(spawner.spawnOne(), "只剩蝙蝠配额且已满额 → 暂不生成");
        assertEquals(3, quota.remaining(EnemyKind.BAT), "蝙蝠配额未被消耗");
    }

    @Test
    void groundEnemiesSpawnOnGroundOrPlatformTops() {
        BlockingQueue<Enemy> q = new LinkedBlockingQueue<>();
        List<GameConfig.Platform> platforms = LevelCatalog.platformsFor(2);
        EnemySpawner spawner = levelSpawner(LevelCatalog.stage(2), new SpawnQuota(), q, new AtomicInteger(0),
                platforms, 11L);
        boolean sawGround = false;
        boolean sawPlatform = false;
        for (int i = 0; i < 300; i++) {
            for (EnemyKind kind : new EnemyKind[]{EnemyKind.TURTLE, EnemyKind.SLIME, EnemyKind.HEDGEHOG}) {
                Enemy e = spawner.create(kind);
                int foot = e.y + e.height;
                if (foot == GameConfig.GROUND_TOP) {
                    sawGround = true;
                } else {
                    // 必须正好落在某个平台顶
                    boolean onTop = false;
                    for (GameConfig.Platform p : platforms) {
                        if (foot == p.y() && e.x >= p.x() && e.x + e.width <= p.x() + p.width()) {
                            onTop = true;
                        }
                    }
                    assertTrue(onTop, kind + " spawned in mid-air at " + e.x + "," + e.y);
                    sawPlatform = true;
                }
                assertTrue(e.x >= 0 && e.x + e.width <= GameConfig.WORLD_WIDTH);
            }
        }
        assertTrue(sawGround, "应能刷在地面");
        assertTrue(sawPlatform, "应能刷在平台顶");
    }

    @Test
    void levelQuotaIsConsumedAndExhausted() {
        StageSpec stage = LevelCatalog.stage(3); // 史莱姆×3、乌龟×2，共 5
        SpawnQuota quota = new SpawnQuota(stage.quota());
        BlockingQueue<Enemy> q = new LinkedBlockingQueue<>();
        AtomicInteger live = new AtomicInteger(0);
        EnemySpawner spawner = levelSpawner(stage, quota, q, live, LevelCatalog.platformsFor(4), 3L);
        assertEquals(5, stage.quotaTotal());
        for (int i = 0; i < 5; i++) {
            assertTrue(spawner.spawnIfRoom(), "第 " + (i + 1) + " 只应生成");
        }
        assertEquals(5, q.size());
        assertEquals(5, spawner.spawnedCount());
        assertTrue(quota.exhausted());
        assertFalse(spawner.spawnOne(), "配额用尽后不能再生成");
        assertEquals(5, q.size());

        // 统计种类数量严格等于配额
        Map<EnemyKind, Integer> counts = new EnumMap<>(EnemyKind.class);
        for (Enemy e : q) {
            counts.merge(e.kind, 1, Integer::sum);
        }
        assertEquals(3, counts.get(EnemyKind.SLIME));
        assertEquals(2, counts.get(EnemyKind.TURTLE));
    }

    @Test
    void fullScreenBlocksSpawnWithoutConsumingQuota() {
        StageSpec stage = LevelCatalog.stage(3);
        SpawnQuota quota = new SpawnQuota(stage.quota());
        BlockingQueue<Enemy> q = new LinkedBlockingQueue<>();
        AtomicInteger live = new AtomicInteger(stage.maxOnScreen());
        EnemySpawner spawner = levelSpawner(stage, quota, q, live, LevelCatalog.platformsFor(4), 5L);
        assertFalse(spawner.spawnIfRoom(), "同屏已满不生成");
        assertTrue(q.isEmpty());
        assertEquals(5, quota.available().stream().mapToInt(quota::remaining).sum(),
                "被上限挡下时不消耗配额");

        live.decrementAndGet();
        assertTrue(spawner.spawnIfRoom());
        assertEquals(1, q.size());
    }

    @Test
    void weightsFollowTableForTimedMode() {
        BlockingQueue<Enemy> q = new LinkedBlockingQueue<>();
        EnemySpawner spawner = new EnemySpawner(q, () -> 0, GameMode.TIMED,
                LevelCatalog.platformsFor(1), () -> 0L, new Random(42));
        Map<EnemyKind, Integer> counts = new EnumMap<>(EnemyKind.class);
        int n = 1200;
        for (int i = 0; i < n; i++) {
            assertTrue(spawner.spawnIfRoom());
        }
        for (Enemy e : q) {
            counts.merge(e.kind, 1, Integer::sum);
        }
        // 权重 3:2:1:1 → 期望 6/14 ≈ 0.428
        double ratio = counts.get(EnemyKind.BAT) / (double) n;
        assertTrue(ratio > 0.36 && ratio < 0.50, "bat ratio " + ratio);
        assertTrue(counts.get(EnemyKind.HEDGEHOG) > 0.05 * n);
        assertTrue(counts.get(EnemyKind.SLIME) > 0.05 * n);
    }

    @Test
    void endlessIntervalDecaysFromEightToTwoSeconds() {
        long[] elapsed = {0};
        EnemySpawner spawner = new EnemySpawner(new LinkedBlockingQueue<>(), () -> 0,
                GameMode.ENDLESS, LevelCatalog.platformsFor(5), () -> elapsed[0], new Random(1));
        assertEquals(8000, spawner.currentIntervalMs());
        elapsed[0] = 3999;
        assertEquals(8000, spawner.currentIntervalMs());
        elapsed[0] = 4000;
        assertEquals(7000, spawner.currentIntervalMs());
        elapsed[0] = 8000;
        assertEquals(6000, spawner.currentIntervalMs());
        elapsed[0] = 20000;
        assertEquals(3000, spawner.currentIntervalMs());
        elapsed[0] = 24000;
        assertEquals(2000, spawner.currentIntervalMs());
        elapsed[0] = 100_000;
        assertEquals(2000, spawner.currentIntervalMs(), "下限 2s");
    }

    @Test
    void timedSpawnerUsesModeInterval() {
        EnemySpawner spawner = new EnemySpawner(new LinkedBlockingQueue<>(), () -> 0,
                GameMode.SURVIVAL, LevelCatalog.platformsFor(2), () -> 0L, new Random(1));
        assertEquals(2600, spawner.currentIntervalMs());
    }

    @Test
    void speedScaleAppliesOnlyToEnemyHorizontalMovement() {
        StageSpec stage5 = LevelCatalog.stage(5);
        BlockingQueue<Enemy> q = new LinkedBlockingQueue<>();
        EnemySpawner spawner = levelSpawner(stage5, new SpawnQuota(stage5.quota()), q,
                new AtomicInteger(0), LevelCatalog.platformsFor(5), 9L);
        Enemy scaled = spawner.create(EnemyKind.TURTLE);
        assertEquals(1.2, scaled.getSpeedScale(), 1e-9, "生成器把关卡速度系数交给敌人");
        Enemy unscaled = spawner.create(EnemyKind.TURTLE);
        assertEquals(1.2, unscaled.getSpeedScale(), 1e-9);

        // 固定位置对比：0.9 倍速走 50 帧 = 45px；1.2 倍速（1.08 px/帧）≈ 54px
        Turtle normal = new Turtle(300, GameConfig.GROUND_TOP - Turtle.HEIGHT, 1);
        normal.spawned = true;
        normal.onGround = true;
        Turtle fast = new Turtle(300, GameConfig.GROUND_TOP - Turtle.HEIGHT, 1);
        fast.spawned = true;
        fast.onGround = true;
        fast.setSpeedScale(1.2);
        for (int i = 0; i < 50; i++) {
            normal.update(1.0);
            fast.update(1.0);
        }
        assertEquals(45, normal.x - 300);
        assertEquals(54, fast.x - 300);
    }

    @Test
    void enemyAndBallSpeedsAreReducedTenPercentAgain() {
        assertEquals(1.8, GameConfig.BAT_SPEED, 1e-9);
        assertEquals(0.9, GameConfig.TURTLE_SPEED, 1e-9);
        assertEquals(1.8, GameConfig.HEDGEHOG_SPEED, 1e-9);
        assertEquals(-10, GameConfig.SLIME_JUMP_VELOCITY, "史莱姆起跳初速 -11 → -10（约 -10%）");
        assertEquals(1.8, GameConfig.BALL_SPEED_SLOW, 1e-9);
        assertEquals(2.7, GameConfig.BALL_SPEED_FAST, 1e-9);

        Bat bat = new Bat(100, 460, 1);
        bat.spawned = true;
        Hedgehog hedge = new Hedgehog(100, GameConfig.GROUND_TOP - Hedgehog.HEIGHT, 1);
        hedge.spawned = true;
        hedge.onGround = true;
        Turtle turtle = new Turtle(100, GameConfig.GROUND_TOP - Turtle.HEIGHT, 1);
        turtle.spawned = true;
        turtle.onGround = true;
        Ball slow = new Ball(100, 100, GameConfig.BALL_SPEED_SLOW, 0, 0, 2000, 2000);
        Ball fast = new Ball(100, 100, GameConfig.BALL_SPEED_FAST, 0, 0, 2000, 2000);
        for (int i = 0; i < 50; i++) {
            bat.update(1.0);
            hedge.update(1.0);
            turtle.update(1.0);
            slow.update(1.0);
            fast.update(1.0);
        }
        assertEquals(90, bat.x - 100, "蝙蝠 1.8 px/帧 × 50 帧");
        assertEquals(90, hedge.x - 100, "刺猬 1.8 px/帧 × 50 帧");
        assertEquals(45, turtle.x - 100, "乌龟 0.9 px/帧 × 50 帧");
        assertEquals(90, slow.x - 100, "慢石球 1.8 px/帧 × 50 帧");
        assertEquals(135, fast.x - 100, "快石球 2.7 px/帧 × 50 帧");
    }

    @Test
    void quotaGiveBackRestoresRemaining() {
        SpawnQuota quota = new SpawnQuota(LevelCatalog.stage(1).quota());
        assertEquals(2, quota.remaining(EnemyKind.TURTLE));
        assertTrue(quota.take(EnemyKind.TURTLE));
        assertEquals(1, quota.remaining(EnemyKind.TURTLE));
        assertFalse(quota.take(EnemyKind.BAT), "没有配额的种类不能取用");
        quota.giveBack(EnemyKind.TURTLE);
        assertEquals(2, quota.remaining(EnemyKind.TURTLE));
        assertFalse(quota.exhausted());
        assertFalse(quota.unlimited());
        // 无限配额
        SpawnQuota unlimited = new SpawnQuota();
        assertTrue(unlimited.unlimited());
        assertTrue(unlimited.take(EnemyKind.BAT));
        assertFalse(unlimited.exhausted());
    }
}
