package mygame.model;

/**
 * 关卡进度：已解锁的最大关号、每关最高星、历史最多金币与最快用时。
 *
 * <p>三项记录相互独立，只在<b>严格更优</b>时覆盖（更高星、更多金币、更短用时）。
 * 重打已通关卡不会清空解锁与历史最优。</p>
 */
public class LevelProgress {

    /** 关卡数量（与 LevelCatalog.STAGE_COUNT 一致）。 */
    public static final int COUNT = LevelCatalog.STAGE_COUNT;

    /** 已解锁的最大关号：1–5；初始 1。 */
    private int unlocked;
    /** 每关最高星数（0–3），下标 0 对应第 1 关。 */
    private final int[] stars = new int[COUNT];
    /** 每关历史最多金币。 */
    private final int[] bestCoins = new int[COUNT];
    /** 每关最快用时（秒，保留 1 位小数）；0 表示暂无记录。 */
    private final double[] bestTimeSeconds = new double[COUNT];

    public LevelProgress() {
        this.unlocked = 1;
    }

    /** 用存档解析出的数据构造（供 LevelProgressStore 使用）。 */
    public LevelProgress(int unlocked, int[] stars, int[] bestCoins, double[] bestTimeSeconds) {
        this.unlocked = clampUnlocked(unlocked);
        if (stars != null && bestCoins != null && bestTimeSeconds != null
                && stars.length == COUNT && bestCoins.length == COUNT && bestTimeSeconds.length == COUNT) {
            for (int i = 0; i < COUNT; i++) {
                this.stars[i] = Math.max(0, Math.min(3, stars[i]));
                this.bestCoins[i] = Math.max(0, bestCoins[i]);
                this.bestTimeSeconds[i] = Math.max(0, bestTimeSeconds[i]);
            }
        }
    }

    private static int clampUnlocked(int n) {
        return Math.max(1, Math.min(COUNT, n));
    }

    // ===================== 查询 =====================

    /** 已解锁的最大关号（1–5）。 */
    public int unlocked() {
        return unlocked;
    }

    /** 第 n 关（1 起始）是否已解锁。 */
    public boolean isUnlocked(int stageNumber) {
        return stageNumber >= 1 && stageNumber <= unlocked;
    }

    /** 第 n 关最高星数（0 表示尚未通关）。 */
    public int starsOf(int stageNumber) {
        return stars[stageNumber - 1];
    }

    /** 第 n 关历史最多金币。 */
    public int bestCoinsOf(int stageNumber) {
        return bestCoins[stageNumber - 1];
    }

    /** 第 n 关最快用时（秒，1 位小数）；0 表示暂无记录。 */
    public double bestTimeOf(int stageNumber) {
        return bestTimeSeconds[stageNumber - 1];
    }

    /** 第 n 关是否已通关（至少 1 星）。 */
    public boolean isCleared(int stageNumber) {
        return stars[stageNumber - 1] >= 1;
    }

    /** 第 n 关是否已满星。 */
    public boolean isPerfect(int stageNumber) {
        return stars[stageNumber - 1] >= 3;
    }

    /** 五关是否全部通关（总评入口条件）。 */
    public boolean allCleared() {
        for (int s : stars) {
            if (s < 1) {
                return false;
            }
        }
        return true;
    }

    /** 总星数（满分 15 ★）。 */
    public int totalStars() {
        int sum = 0;
        for (int s : stars) {
            sum += s;
        }
        return sum;
    }

    /** 累计金币：五关各自历史最多金币之和。 */
    public int totalCoins() {
        int sum = 0;
        for (int c : bestCoins) {
            sum += c;
        }
        return sum;
    }

    /** 累计用时：五关各自最快用时之和（秒，1 位小数）。 */
    public double totalTimeSeconds() {
        double sum = 0;
        for (double t : bestTimeSeconds) {
            sum += t;
        }
        return round1(sum);
    }

    // ===================== 更新 =====================

    /**
     * 记录一次过关：解锁下一关（封顶 5），并独立刷新三项最优记录。
     *
     * @param stageNumber 1–5
     * @param stars       本次星级（1–3）
     * @param coins       本局金币数
     * @param timeSec     本次用时（秒，1 位小数）
     */
    public void recordClear(int stageNumber, int stars, int coins, double timeSec) {
        if (stageNumber < 1 || stageNumber > COUNT) {
            throw new IllegalArgumentException("stage number out of range: " + stageNumber);
        }
        int idx = stageNumber - 1;
        int safeStars = Math.max(0, Math.min(3, stars));
        if (safeStars > this.stars[idx]) {
            this.stars[idx] = safeStars;
        }
        if (coins > bestCoins[idx]) {
            bestCoins[idx] = coins;
        }
        double t = round1(Math.max(0, timeSec));
        if (t > 0 && (bestTimeSeconds[idx] <= 0 || t < bestTimeSeconds[idx])) {
            bestTimeSeconds[idx] = t;
        }
        unlocked = Math.max(unlocked, Math.min(COUNT, stageNumber + 1));
    }

    /** 直接设置解锁进度（主要是测试与默认档重建用）。 */
    public void setUnlocked(int n) {
        unlocked = clampUnlocked(n);
    }

    /** 四舍五入到 1 位小数。 */
    public static double round1(double v) {
        return Math.round(v * 10.0) / 10.0;
    }

    /**
     * 三星判定（表 3）：
     * <ul>
     *   <li>★：在时限内达成目标并过关（基础 1 星）；</li>
     *   <li>+★ 时间星：结算时剩余时间 ≥ 时限的 40%；</li>
     *   <li>+★ 金币星：结算时本局金币数 ≥ 该关 coinStarMin。</li>
     * </ul>
     */
    public static int computeStars(StageSpec spec, int coins, double remainingMs) {
        int result = 1;
        double limitMs = spec.timeLimitSeconds() * 1000.0;
        if (remainingMs + 1e-6 >= limitMs * 0.4) {
            result++;
        }
        if (coins >= spec.coinStarMin()) {
            result++;
        }
        return result;
    }

    /** 复制一份（避免外部修改内部状态）。 */
    public LevelProgress copy() {
        return new LevelProgress(unlocked, stars.clone(), bestCoins.clone(), bestTimeSeconds.clone());
    }
}
