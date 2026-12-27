package mygame.model;

/**
 * 四种模式及其配置字段（改版需求说明书 二（四））。
 *
 * <p>模式差异集中在规则模型：显示名、描述、回合秒数、初始爱心数、碰敌策略、
 * 存档文件名、生成参数与障碍权重都保存在枚举常量里，界面层只按模式选择样式与文案。</p>
 */
public enum GameMode {

    /** 限时模式：30 秒倒计时，按金币数记成绩。 */
    TIMED("限时模式", "30 秒内尽量多地收集金币",
            30, 0, ContactPolicy.KNOCKBACK, "record-timed.txt", "最多金币",
            1, 4, 3200, 1, new int[]{3, 2, 1, 1}),

    /** 生存模式：3 颗爱心，碰敌扣心并回出生点。 */
    SURVIVAL("生存模式", "3 颗爱心，碰敌扣 1 颗并回到出生点",
            0, 3, ContactPolicy.DRAIN_RESPAWN, "record-survival.txt", "最长存活",
            2, 6, 2600, 1, new int[]{2, 2, 2, 1}),

    /** 无限模式：无时间与生命限制，Esc 主动结算。 */
    ENDLESS("无限模式", "没有时间与生命限制，按 Esc 主动结算",
            0, 0, ContactPolicy.KNOCKBACK, "record-endless.txt", "最多金币",
            5, 8, 8000, 2, new int[]{2, 2, 2, 1}),

    /** 关卡模式：5 关闯关、三星评价、逐关解锁。 */
    LEVELS("关卡模式", "5 关闯关 · 三星挑战 · 逐关解锁",
            0, 3, ContactPolicy.DRAIN_IN_PLACE, "progress-levels.txt", "最高星",
            1, 0, 0, 0, new int[]{0, 0, 0, 0});

    /** 无限模式刷怪间隔下限（2s）。 */
    public static final long ENDLESS_MIN_INTERVAL_MS = 2000L;
    /** 无限模式刷怪间隔阶梯：起步 8s，每 4s 减 1s。 */
    public static final long ENDLESS_START_INTERVAL_MS = 8000L;
    public static final long ENDLESS_DECAY_STEP_MS = 4000L;

    private final String displayName;
    private final String description;
    private final int roundSeconds;
    private final int initialLives;
    private final ContactPolicy contactPolicy;
    private final String recordFile;
    private final String recordLabel;
    private final int layoutId;
    private final int maxEnemies;
    private final int spawnIntervalMs;
    private final int ballCount;
    /** 障碍权重：蝙蝠 / 乌龟 / 史莱姆 / 刺猬（表 6）。 */
    private final int[] weights;

    GameMode(String displayName, String description, int roundSeconds, int initialLives,
             ContactPolicy contactPolicy, String recordFile, String recordLabel,
             int layoutId, int maxEnemies, int spawnIntervalMs, int ballCount, int[] weights) {
        this.displayName = displayName;
        this.description = description;
        this.roundSeconds = roundSeconds;
        this.initialLives = initialLives;
        this.contactPolicy = contactPolicy;
        this.recordFile = recordFile;
        this.recordLabel = recordLabel;
        this.layoutId = layoutId;
        this.maxEnemies = maxEnemies;
        this.spawnIntervalMs = spawnIntervalMs;
        this.ballCount = ballCount;
        this.weights = weights.clone();
    }

    public String displayName() {
        return displayName;
    }

    public String description() {
        return description;
    }

    /** 回合秒数；无倒计时的模式为 0。 */
    public int roundSeconds() {
        return roundSeconds;
    }

    /** 初始爱心数；无生命限制的模式为 0。 */
    public int initialLives() {
        return initialLives;
    }

    public ContactPolicy contactPolicy() {
        return contactPolicy;
    }

    public String recordFile() {
        return recordFile;
    }

    public String recordLabel() {
        return recordLabel;
    }

    /** 非关卡模式使用的默认平台布局 id（见 {@link LevelCatalog#platformsFor(int)}）。 */
    public int layoutId() {
        return layoutId;
    }

    public int maxEnemies() {
        return maxEnemies;
    }

    public int spawnIntervalMs() {
        return spawnIntervalMs;
    }

    public int ballCount() {
        return ballCount;
    }

    /** 指定障碍种类的权重（表 6）。 */
    public int weightOf(EnemyKind kind) {
        return weights[kind.ordinal()];
    }

    /** 权重副本。 */
    public int[] weights() {
        return weights.clone();
    }

    public boolean hasCountdown() {
        return roundSeconds > 0;
    }

    public boolean hasLives() {
        return initialLives > 0;
    }

    public boolean isLevelMode() {
        return this == LEVELS;
    }
}
