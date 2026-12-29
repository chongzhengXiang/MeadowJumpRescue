package mygame.model;

import java.util.Arrays;
import java.util.BitSet;

/**
 * 探索闯关进度（内存模型）：每关是否通关、历史最高星数、最快用时、最多金币、最多晶石，
 * 以及小地图迷雾的已探索位图。
 *
 * <p>与 {@link CoopProgress} 同风格：通关 / 用时 / 金币 / 晶石记录只增不减
 * （用时取最小正值、金币与晶石取最大、通关取「或」）；星级由历史最佳用时与最多晶石推导
 * （见 {@link #recordClear}），保证选关页逐项条件与星星数一致。探索位图只增不减
 * （{@link #mergeExplored} 取并集）。关卡数量由 {@link ExploreCatalog#LEVEL_COUNT} 决定。</p>
 *
 * <p>评价（C1）：每关满分 {@link ExploreCatalog#STARS_PER_LEVEL} = 3 星 —— 过关 1★；
 * 通关用时 ≤ 关卡 {@link ExploreLevel#parTimeSec()} 再 +1★；集齐本关全部晶石再 +1★
 * （无晶石的关卡不给晶石星）。探索度（小地图百分比）单独统计，不参与星级。</p>
 *
 * <p>探索格网尺寸由关卡世界宽度决定（见 {@link ExploreFog}）：第 1 关 1600px → 10 列 × 4 行 = 40 格。</p>
 */
public final class ExploreProgress {

    private final boolean[] cleared;
    private final int[] stars;
    private final double[] bestTimeSec;
    private final int[] bestCoins;
    private final int[] bestPearls;
    /** 每关的已探索位图（下标 = 关号 - 1；位下标 = 行优先格号）。 */
    private final BitSet[] explored;

    /** 空进度。 */
    public ExploreProgress() {
        int n = ExploreCatalog.LEVEL_COUNT;
        this.cleared = new boolean[n];
        this.stars = new int[n];
        this.bestTimeSec = new double[n];
        this.bestCoins = new int[n];
        this.bestPearls = new int[n];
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

    /** 第 {@code levelNumber} 关的历史最多金币数。 */
    public int bestCoinsOf(int levelNumber) {
        check(levelNumber);
        return bestCoins[levelNumber - 1];
    }

    /** 第 {@code levelNumber} 关的历史最多晶石数。 */
    public int bestPearlsOf(int levelNumber) {
        check(levelNumber);
        return bestPearls[levelNumber - 1];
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

    // ===================== 通关记录 =====================

    /**
     * 记录一次通关：星级 / 用时 / 金币 / 晶石各项分别取历史最佳（通关置为已通过）。
     *
     * <p>星级（C4 前置调整）：不再只认本局传入的星数，而是先并入本局用时与晶石，再用
     * {@link #computeStars} 按“历史最佳用时 + 历史最多晶石”重新推导并与已存星级取最大。
     * 这样选关页逐项 √ 的判定与星星数永远一致（玩家只会升星，不会掉星）。</p>
     *
     * @param starCount 本局星级（0~{@link ExploreCatalog#STARS_PER_LEVEL}，超出会被夹取）
     * @return 是否有任意一项被刷新（用于决定是否需要写盘与「新纪录」提示）
     */
    public boolean recordClear(int levelNumber, int starCount, double timeSec, int coins, int pearls) {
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
        int p = Math.max(0, pearls);
        if (p > bestPearls[i]) {
            bestPearls[i] = p;
            changed = true;
        }
        if (Double.isFinite(timeSec) && timeSec > 0
                && (bestTimeSec[i] <= 0 || timeSec < bestTimeSec[i])) {
            bestTimeSec[i] = timeSec;
            changed = true;
        }
        int derived = computeStars(ExploreCatalog.level(levelNumber), bestTimeSec[i], bestPearls[i]);
        int s = Math.max(Math.max(0, Math.min(ExploreCatalog.STARS_PER_LEVEL, starCount)), derived);
        if (s > stars[i]) {
            stars[i] = s;
            changed = true;
        }
        return changed;
    }

    /**
     * 单关星级（与 {@link CoopProgress#computeStars} 同构）：过关 1★；
     * 用时不超过 {@link ExploreLevel#parTimeSec()} 再 +1★；
     * 集齐本关全部晶石再 +1★（没有晶石的关卡不给这一颗，避免白送满星）。
     */
    public static int computeStars(ExploreLevel level, double timeSec, int pearls) {
        if (level == null) {
            throw new IllegalArgumentException("explore level must not be null");
        }
        int s = 1;
        int totalPearls = level.pearls().size();
        if (totalPearls > 0 && pearls >= totalPearls) {
            s++;
        }
        if (Double.isFinite(timeSec) && timeSec > 0 && timeSec <= level.parTimeSec()) {
            s++;
        }
        return Math.min(ExploreCatalog.STARS_PER_LEVEL, s);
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

    /** 全部关卡已获得的总星数。 */
    public int totalStars() {
        int sum = 0;
        for (int s : stars) {
            sum += s;
        }
        return sum;
    }

    /**
     * 第 {@code levelNumber} 关是否解锁：第 1 关始终解锁，之后需上一关已通关。
     */
    public boolean isUnlocked(int levelNumber) {
        check(levelNumber);
        return levelNumber == 1 || cleared[levelNumber - 2];
    }

    /** 清空为初始状态（测试 / 坏档重置用）。 */
    public void reset() {
        Arrays.fill(cleared, false);
        Arrays.fill(stars, 0);
        Arrays.fill(bestTimeSec, 0);
        Arrays.fill(bestCoins, 0);
        Arrays.fill(bestPearls, 0);
        for (BitSet bits : explored) {
            bits.clear();
        }
    }
}
