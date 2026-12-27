package mygame.model;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.HashSet;
import java.util.List;
import java.util.Set;

import org.junit.jupiter.api.Test;

/** 5 关表、3 套布局（+2 组合）与固定金币点位可达性。 */
class LevelCatalogTest {

    @Test
    void fiveStagesWithExpectedNames() {
        List<StageSpec> stages = LevelCatalog.stages();
        assertEquals(5, stages.size());
        assertEquals(List.of("草坪启程", "夜空蝠影", "黏黏草地", "荆棘通道", "终章冲刺"),
                stages.stream().map(StageSpec::name).toList());
        assertEquals(5, LevelCatalog.STAGE_COUNT);
        assertEquals(15, LevelCatalog.MAX_STARS);
    }

    @Test
    void threeBaseLayoutsAreDistinctAndWellFormed() {
        Set<String> seen = new HashSet<>();
        for (int id = 1; id <= 5; id++) {
            List<GameConfig.Platform> ps = LevelCatalog.platformsFor(id);
            assertFalse(ps.isEmpty(), "layout " + id + " must not be empty");
            for (GameConfig.Platform p : ps) {
                assertTrue(p.x() >= 0 && p.x() + p.width() <= GameConfig.WORLD_WIDTH, "platform in world x");
                assertTrue(p.y() > 0 && p.y() < GameConfig.GROUND_TOP, "platform above ground");
                assertTrue(p.width() > 0 && p.height() > 0);
            }
            assertTrue(seen.add(ps.toString()), "layout " + id + " must be unique");
        }
        assertEquals(3, LevelCatalog.LAYOUT_A.size(), "A：三块低台");
        assertEquals(5, LevelCatalog.LAYOUT_B.size(), "B：双层高台");
        for (GameConfig.Platform p : LevelCatalog.LAYOUT_C) {
            assertTrue(p.width() <= 100, "C：窄平台");
        }
        assertEquals(4, LevelCatalog.LAYOUT_A_PLUS.size(), "A + 中央高台");
        assertEquals(8, LevelCatalog.LAYOUT_FULL.size(), "B+C 全平台");
        assertThrows(IllegalArgumentException.class, () -> LevelCatalog.platformsFor(0));
        assertThrows(IllegalArgumentException.class, () -> LevelCatalog.platformsFor(6));
    }

    @Test
    void platformStepsAreJumpable() {
        // 相邻可达平台的高度差不超过约 100px（单次跳跃峰值约 105px）
        for (int id = 1; id <= 5; id++) {
            List<GameConfig.Platform> ps = LevelCatalog.platformsFor(id);
            // 每个平台要么距地面 ≤ 100px，要么能由另一个平台按 ≤ 100px 高度差到达
            for (GameConfig.Platform target : ps) {
                int riseFromGround = GameConfig.GROUND_TOP - target.y();
                if (riseFromGround <= 100) {
                    continue;
                }
                boolean fromOther = false;
                for (GameConfig.Platform other : ps) {
                    if (other == target) {
                        continue;
                    }
                    int rise = other.y() - target.y();
                    if (rise > 0 && rise <= 100) {
                        fromOther = true;
                        break;
                    }
                }
                assertTrue(fromOther, "layout " + id + " platform at " + target + " is unreachable");
            }
        }
    }

    @Test
    void fixedCoinsMatchTableCountsAndStayInWorld() {
        for (StageSpec s : LevelCatalog.stages()) {
            List<int[]> pos = LevelCatalog.coinPositionsFor(s.number());
            assertEquals(s.coinTotal(), pos.size(),
                    "stage " + s.number() + " 金币总投放枚数须等于表 6-1");
            Set<String> uniq = new HashSet<>();
            for (int[] p : pos) {
                int cx = p[0], cy = p[1];
                assertTrue(cx >= 0 && cx + Coin.SIZE <= GameConfig.WORLD_WIDTH);
                assertTrue(cy >= 0 && cy + Coin.SIZE <= GameConfig.GROUND_TOP);
                assertTrue(uniq.add(cx + "," + cy), "duplicate coin position");
            }
        }
    }

    @Test
    void everyCoinIsReachableFromGroundOrPlatform() {
        // 站在某个支撑面上（地面或平台）的玩家碰撞盒与金币相交 → 金币可达
        for (StageSpec s : LevelCatalog.stages()) {
            List<GameConfig.Platform> ps = LevelCatalog.platformsFor(s.layoutId());
            for (int[] p : LevelCatalog.coinPositionsFor(s.number())) {
                Coin coin = new Coin(p[0], p[1]);
                boolean reachable = standingOnGroundHits(coin) || standingOnPlatformHits(coin, ps);
                assertTrue(reachable, "stage " + s.number() + " coin at (" + p[0] + "," + p[1]
                        + ") is not reachable from any support");
            }
        }
    }

    private static boolean standingOnGroundHits(Coin coin) {
        int topY = GameConfig.GROUND_TOP - GameConfig.PLAYER_HEIGHT;
        // 地面可站 x ∈ [0, WORLD_WIDTH - PLAYER_WIDTH]
        int minPlayerX = 0;
        int maxPlayerX = GameConfig.WORLD_WIDTH - GameConfig.PLAYER_WIDTH;
        return horizontalReach(coin, minPlayerX, maxPlayerX) && verticalHit(coin, GameConfig.GROUND_TOP, topY);
    }

    private static boolean standingOnPlatformHits(Coin coin, List<GameConfig.Platform> platforms) {
        for (GameConfig.Platform p : platforms) {
            if (p.width() < GameConfig.PLAYER_WIDTH) {
                continue;
            }
            int minPlayerX = p.x();
            int maxPlayerX = p.x() + p.width() - GameConfig.PLAYER_WIDTH;
            int topY = p.y() - GameConfig.PLAYER_HEIGHT;
            if (horizontalReach(coin, minPlayerX, maxPlayerX) && verticalHit(coin, p.y(), topY)) {
                return true;
            }
        }
        return false;
    }

    private static boolean horizontalReach(Coin coin, int minPlayerX, int maxPlayerX) {
        // 存在 px ∈ [minPlayerX, maxPlayerX] 使 [px, px+32) 与 [coin.x, coin.x+36) 相交
        return coin.x < maxPlayerX + GameConfig.PLAYER_WIDTH && minPlayerX < coin.x + Coin.SIZE;
    }

    private static boolean verticalHit(Coin coin, int surfaceTopY, int playerTopY) {
        return coin.y < surfaceTopY && coin.y + Coin.SIZE > playerTopY;
    }

    @Test
    void coinsForCreatesFreshInstances() {
        List<Coin> a = LevelCatalog.coinsFor(1);
        List<Coin> b = LevelCatalog.coinsFor(1);
        assertEquals(10, a.size());
        assertNotEquals(a.get(0), b.get(0));
        assertEquals(a.get(0).x, b.get(0).x);
        assertEquals(a.get(0).y, b.get(0).y);
    }

    @Test
    void coinPositionsOutOfRangeRejected() {
        assertThrows(IllegalArgumentException.class, () -> LevelCatalog.coinPositionsFor(0));
        assertThrows(IllegalArgumentException.class, () -> LevelCatalog.coinPositionsFor(6));
        assertThrows(IllegalArgumentException.class, () -> LevelCatalog.coinsFor(7));
    }
}
