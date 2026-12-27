package mygame.model;

import java.util.Arrays;

/**
 * 双人闯关进度：每关最好星数、最快用时、最多晶石数（内存模型）。
 *
 * <p>记录只增不减（取历史最佳）：星数取最大、晶石数取最大、用时取最小的正值。
 * 关卡数量由 {@link CoopCatalog#LEVEL_COUNT} 决定，旧存档里多余的关号在读取时会被拒绝。</p>
 */
public final class CoopProgress {

    private final int[] stars;
    private final double[] bestTimeSec;
    private final int[] bestCrystals;

    /** 空进度（全 0）。 */
    public CoopProgress() {
        int n = CoopCatalog.LEVEL_COUNT;
        this.stars = new int[n];
        this.bestTimeSec = new double[n];
        this.bestCrystals = new int[n];
    }

    private void check(int levelNumber) {
        if (levelNumber < 1 || levelNumber > CoopCatalog.LEVEL_COUNT) {
            throw new IllegalArgumentException("coop level out of range: " + levelNumber);
        }
    }

    /** 第 {@code levelNumber} 关的历史最高星数（0~3）。 */
    public int starsOf(int levelNumber) {
        check(levelNumber);
        return stars[levelNumber - 1];
    }

    /** 第 {@code levelNumber} 关的最快通关用时（秒）；未通关为 0。 */
    public double bestTimeOf(int levelNumber) {
        check(levelNumber);
        return bestTimeSec[levelNumber - 1];
    }

    /** 第 {@code levelNumber} 关的历史最多晶石数。 */
    public int bestCrystalsOf(int levelNumber) {
        check(levelNumber);
        return bestCrystals[levelNumber - 1];
    }

    /**
     * 记录一次通关：各项分别取历史最佳。
     *
     * @return 是否有任意一项被刷新（用于决定是否需要写盘）
     */
    public boolean recordClear(int levelNumber, int starCount, double timeSec, int crystals) {
        check(levelNumber);
        int i = levelNumber - 1;
        boolean changed = false;
        int s = Math.max(0, Math.min(CoopCatalog.STARS_PER_LEVEL, starCount));
        if (s > stars[i]) {
            stars[i] = s;
            changed = true;
        }
        int c = Math.max(0, crystals);
        if (c > bestCrystals[i]) {
            bestCrystals[i] = c;
            changed = true;
        }
        if (Double.isFinite(timeSec) && timeSec > 0
                && (bestTimeSec[i] <= 0 || timeSec < bestTimeSec[i])) {
            bestTimeSec[i] = timeSec;
            changed = true;
        }
        return changed;
    }

    /**
     * 双人闯关的单关星级：过关 1★；用时不超过 {@link CoopLevel#parTimeSec()} 再 +1★；
     * 集齐本关全部晶石再 +1★（满分 3★）。
     */
    public static int computeStars(CoopLevel level, double timeSec, int crystals) {
        if (level == null) {
            throw new IllegalArgumentException("coop level must not be null");
        }
        int s = 1;
        if (crystals >= level.crystalTotal()) {
            s++;
        }
        if (Double.isFinite(timeSec) && timeSec > 0 && timeSec <= level.parTimeSec()) {
            s++;
        }
        return Math.min(CoopCatalog.STARS_PER_LEVEL, s);
    }

    /**
     * 第 {@code levelNumber} 关是否已解锁：第 1 关始终解锁，之后每关需上一关已通关（星数 &gt; 0）。
     */
    public boolean isUnlocked(int levelNumber) {
        check(levelNumber);
        return levelNumber == 1 || stars[levelNumber - 2] > 0;
    }

    /** 已获得的总星数。 */
    public int totalStars() {
        int sum = 0;
        for (int s : stars) {
            sum += s;
        }
        return sum;
    }

    /** 已通关的关数（星数 > 0）。 */
    public int clearedCount() {
        int n = 0;
        for (int s : stars) {
            if (s > 0) {
                n++;
            }
        }
        return n;
    }

    /** 清空为初始状态（测试 / 坏档重置用）。 */
    public void reset() {
        Arrays.fill(stars, 0);
        Arrays.fill(bestTimeSec, 0);
        Arrays.fill(bestCrystals, 0);
    }
}
