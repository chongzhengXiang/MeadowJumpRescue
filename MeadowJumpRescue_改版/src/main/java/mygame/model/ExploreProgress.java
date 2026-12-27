package mygame.model;

import java.util.Arrays;
import java.util.BitSet;

/**
 * 探索闯关进度（内存模型）：每关是否通关、最快用时、最多金币数、以及小地图迷雾的已探索位图。
 *
 * <p>与 {@link CoopProgress} 同风格：通关 / 用时 / 金币记录只增不减（用时取最小正值、金币取最大、通关取「或」）；
 * 探索位图只增不减（{@link #mergeExplored} 取并集）。关卡数量由 {@link ExploreCatalog#LEVEL_COUNT} 决定。</p>
 *
 * <p>探索格网尺寸由关卡世界宽度决定（见 {@link ExploreFog}）：第 1 关 1600px → 10 列 × 4 行 = 40 格。</p>
 */
public final class ExploreProgress {

    private final boolean[] cleared;
    private final double[] bestTimeSec;
    private final int[] bestCoins;
    /** 每关的已探索位图（下标 = 关号 - 1；位下标 = 行优先格号）。 */
    private final BitSet[] explored;

    /** 空进度。 */
    public ExploreProgress() {
        int n = ExploreCatalog.LEVEL_COUNT;
        this.cleared = new boolean[n];
        this.bestTimeSec = new double[n];
        this.bestCoins = new int[n];
        this.explored = new BitSet[n];
        for (int i = 0; i < n; i++) {
            this.explored[i] = new BitSet();
        }
    }

    private void check(int levelNumber) {
        if (levelNumber < 1 || levelNumber > ExploreCatalog.LEVEL_COUNT) {
            throw new IllegalArgumentException("explore level out of range: " + levelNumber);
        }
    }

    /** 第 {@code levelNumber} 关是否已通关。 */
    public boolean isCleared(int levelNumber) {
        check(levelNumber);
        return cleared[levelNumber - 1];
    }

    /** 第 {@code levelNumber} 关的最快通关用时（秒）；未通关为 0。 */
    public double bestTimeOf(int levelNumber) {
        check(levelNumber);
        return bestTimeSec[levelNumber - 1];
    }

    /** 第 {@code levelNumber} 关的历史最多金币数。 */
    public int bestCoinsOf(int levelNumber) {
        check(levelNumber);
        return bestCoins[levelNumber - 1];
    }

    // ===================== 探索迷雾 =====================

    /** 第 {@code levelNumber} 关的已探索位图副本（修改副本不影响进度）。 */
    public BitSet exploredOf(int levelNumber) {
        check(levelNumber);
        return (BitSet) explored[levelNumber - 1].clone();
    }

    /**
     * 把一局的已探索位图并入第 {@code levelNumber} 关的持久化位图（取并集，只增不减）。
     * 超出当前关卡格网范围的位会被丢弃。
     *
     * @return 是否有新增格子（用于决定是否需要写盘）
     */
    public boolean mergeExplored(int levelNumber, BitSet bits) {
        check(levelNumber);
        if (bits == null || bits.isEmpty()) {
            return false;
        }
        int worldWidth = ExploreCatalog.level(levelNumber).worldWidth();
        BitSet incoming = (BitSet) bits.clone();
        ExploreFog.trim(incoming, worldWidth);
        if (incoming.isEmpty()) {
            return false;
        }
        BitSet dst = explored[levelNumber - 1];
        BitSet before = (BitSet) dst.clone();
        dst.or(incoming);
        return !dst.equals(before);
    }

    /** 第 {@code levelNumber} 关的已探索格数。 */
    public int exploredCount(int levelNumber) {
        check(levelNumber);
        return ExploreFog.count(explored[levelNumber - 1],
                ExploreCatalog.level(levelNumber).worldWidth());
    }

    /** 第 {@code levelNumber} 关的探索百分比（向下取整，全部点亮才 100）。 */
    public int explorationPercent(int levelNumber) {
        check(levelNumber);
        return ExploreFog.percent(explored[levelNumber - 1],
                ExploreCatalog.level(levelNumber).worldWidth());
    }

    /**
     * 记录一次通关：各项分别取历史最佳。
     *
     * @return 是否有任意一项被刷新（用于决定是否需要写盘）
     */
    public boolean recordClear(int levelNumber, double timeSec, int coins) {
        check(levelNumber);
        int i = levelNumber - 1;
        boolean changed = false;
        if (!cleared[i]) {
            cleared[i] = true;
            changed = true;
        }
        int c = Math.max(0, coins);
        if (c > bestCoins[i]) {
            bestCoins[i] = c;
            changed = true;
        }
        if (Double.isFinite(timeSec) && timeSec > 0
                && (bestTimeSec[i] <= 0 || timeSec < bestTimeSec[i])) {
            bestTimeSec[i] = timeSec;
            changed = true;
        }
        return changed;
    }

    /** 已通关的关数。 */
    public int clearedCount() {
        int n = 0;
        for (boolean b : cleared) {
            if (b) {
                n++;
            }
        }
        return n;
    }

    /**
     * 第 {@code levelNumber} 关是否解锁：第 1 关始终解锁，之后需上一关已通关。
     * A 阶段只有 1 关，恒为 true。
     */
    public boolean isUnlocked(int levelNumber) {
        check(levelNumber);
        return levelNumber == 1 || cleared[levelNumber - 2];
    }

    /** 清空为初始状态（测试 / 坏档重置用）。 */
    public void reset() {
        Arrays.fill(cleared, false);
        Arrays.fill(bestTimeSec, 0);
        Arrays.fill(bestCoins, 0);
        for (BitSet bits : explored) {
            bits.clear();
        }
    }
}
