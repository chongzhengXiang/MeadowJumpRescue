package mygame.model;

import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * 规则容器（改版）：由 {@link GameMode} 与 {@link StageSpec} 驱动，集中管理精灵列表、
 * 计分、金币 / 踩踏计数、爱心、倒计时与结算结果。
 *
 * <p>模式差异都收在这里：倒计时是否推进、爱心是否生效、达标与失败如何判定；
 * 控制器只在“碰敌处理”处读取 {@link ContactPolicy}。</p>
 */
public class GameState {

    /** 一局的结果（只允许结算一次）。 */
    public enum Outcome { NONE, CLEARED, FAILED }

    // 常量别名：单一来源在 GameConfig
    public static final int WORLD_WIDTH = GameConfig.WORLD_WIDTH;
    public static final int WORLD_HEIGHT = GameConfig.WORLD_HEIGHT;
    public static final int GROUND_TOP = GameConfig.GROUND_TOP;
    public static final int PEARL_POINTS = GameConfig.PEARL_POINTS;
    public static final int STOMP_POINTS = GameConfig.STOMP_POINTS;

    private final GameMode mode;
    /** 关卡模式对应的关卡规格；非关卡模式为 null。 */
    private final StageSpec stage;
    /** 本局时限（毫秒）；无倒计时为 0。 */
    private final double durationMs;

    /** 写时复制的精灵列表：遍历时允许安全添加。 */
    private final List<Sprite> sprites = new CopyOnWriteArrayList<>();
    /** 结算与分数共用的锁。 */
    private final Object lock = new Object();

    private int score = 0;
    private int coins = 0;
    private int stomps = 0;
    private volatile int lives;
    /** 回合已用逻辑时间（毫秒，double 保留 1/60s 精度）；无限模式不累计。 */
    private double elapsedMs = 0;
    /** 逻辑时钟（毫秒）：始终推进，用于敌人寿命等。 */
    private double logicalMs = 0;
    /** 逻辑帧计数（每帧 +1）。 */
    private long frameIndex = 0;
    private Outcome outcome = Outcome.NONE;
    private boolean targetReached = false;
    private long targetReachedFrame = -1;
    private boolean endRequested = false;

    /** 已收集金币的原子计数（供生成器线程/测试读取）。 */
    private final AtomicInteger coinsCollected = new AtomicInteger();

    /**
     * @param mode  游戏模式
     * @param stage 关卡规格；非关卡模式传 null
     */
    public GameState(GameMode mode, StageSpec stage) {
        if (mode == null) {
            throw new IllegalArgumentException("mode must not be null");
        }
        if (mode.isLevelMode() && stage == null) {
            throw new IllegalArgumentException("LEVELS mode requires a StageSpec");
        }
        this.mode = mode;
        this.stage = mode.isLevelMode() ? stage : null;
        if (mode.hasCountdown()) {
            this.durationMs = mode.roundSeconds() * 1000.0;
        } else if (this.stage != null) {
            this.durationMs = this.stage.timeLimitSeconds() * 1000.0;
        } else {
            this.durationMs = 0;
        }
        this.lives = this.stage != null ? this.stage.lives() : mode.initialLives();
    }

    // ===================== 精灵管理 =====================

    /** 添加一个精灵；null 直接拒绝。 */
    public void add(Sprite s) {
        if (s == null) {
            throw new IllegalArgumentException("cannot add a null sprite");
        }
        sprites.add(s);
    }

    /** 帧内统一移除 alive=false 的精灵（步 3）。 */
    public void removeDead() {
        sprites.removeIf(s -> !s.alive);
    }

    /** 推进所有精灵一帧（步 5）。 */
    public void update(double delta) {
        for (Sprite s : sprites) {
            s.update(delta);
        }
    }

    // ===================== 逻辑时钟 =====================

    /**
     * 推进 1 个逻辑帧（默认 1000/60 ms）：逻辑帧号 +1、逻辑时钟推进；
     * 限时 / 生存 / 关卡累计回合时间；无限模式不计时。
     */
    public void tick(double elapsedMs) {
        if (elapsedMs <= 0) {
            return;
        }
        frameIndex++;
        logicalMs += elapsedMs;
        if (mode != GameMode.ENDLESS) {
            this.elapsedMs += elapsedMs;
        }
    }

    // ===================== 收集、踩踏与计分 =====================

    /** 收金币的唯一入口：标记移除、加分、计数、尝试登记关卡达标。 */
    public void collectCoin(Coin c) {
        if (c == null || !c.alive) {
            return;
        }
        c.alive = false;
        synchronized (lock) {
            score = Math.max(0, score + PEARL_POINTS);
            coins++;
            coinsCollected.incrementAndGet();
            checkTargetLocked();
        }
    }

    /**
     * 踩踏击杀入口：仅可踩敌人有效。命中当帧加分、计踩死数，
     * 具体死亡 / 缩壳由 {@link Enemy#onStomp()} 负责。
     *
     * @return true 表示本次踩踏被结算
     */
    public boolean stomp(Enemy enemy) {
        if (enemy == null || !enemy.alive || !enemy.canBeStomped() || enemy.isShell()) {
            return false;
        }
        synchronized (lock) {
            enemy.onStomp();
            score = Math.max(0, score + STOMP_POINTS);
            stomps++;
            checkTargetLocked();
        }
        return true;
    }

    /** 加分（p 可以为负），分数下限为 0。 */
    public void addScore(int p) {
        synchronized (lock) {
            score = Math.max(0, score + p);
        }
    }

    /** 扣 1 颗心，最低为 0。 */
    public void loseLife() {
        if (lives > 0) {
            lives--;
        }
    }

    /** 主动结算请求（无限模式 Esc、关卡达标后 Enter / Esc）。 */
    public void requestEnd() {
        endRequested = true;
    }

    /** 取出并清除主动结算请求。 */
    public boolean takeEndRequest() {
        boolean v = endRequested;
        endRequested = false;
        return v;
    }

    /** 抄下当前达标状态（供步 9 判断“同帧达标”）。 */
    public boolean isTargetMet() {
        if (stage == null) {
            return false;
        }
        return switch (stage.goal()) {
            case COLLECT_COINS -> coins >= stage.goalCount();
            case STOMP_ENEMIES -> stomps >= stage.goalCount();
            case SURVIVE -> false;
        };
    }

    /**
     * 关卡模式：是否已拾取完本关投放的全部金币（非关卡模式恒为 false）。
     * 收满全部金币时控制器立即判过关，无需再等 Enter 或倒计时。
     */
    public boolean allCoinsCollected() {
        synchronized (lock) {
            return stage != null && stage.coinTotal() > 0 && coins >= stage.coinTotal();
        }
    }

    private void checkTargetLocked() {
        if (stage != null && !targetReached && isTargetMet()) {
            targetReached = true;
            targetReachedFrame = frameIndex;
        }
    }

    // ===================== 结束判定 =====================

    /** 时限是否耗尽（无限 / 生存无时限，恒为 false）。 */
    public boolean isTimeUp() {
        return durationMs > 0 && elapsedMs >= durationMs - 1e-6;
    }

    /** 有爱心机制的模式是否爱心归零。 */
    public boolean isOutOfLives() {
        return mode.hasLives() && lives <= 0;
    }

    /** 是否已结算。 */
    public boolean isGameOver() {
        return outcome != Outcome.NONE;
    }

    /** 是否过关（关卡模式结算为 CLEARED）。 */
    public boolean isStageCleared() {
        return outcome == Outcome.CLEARED;
    }

    /** 是否失败（关卡模式结算为 FAILED）。 */
    public boolean isFailed() {
        return outcome == Outcome.FAILED;
    }

    /**
     * 结算闩锁：第一次调用生效并记录结果，之后重复调用返回 false、不再改变结果。
     */
    public boolean finish(Outcome result) {
        if (result == null || result == Outcome.NONE) {
            return false;
        }
        synchronized (lock) {
            if (outcome != Outcome.NONE) {
                return false;
            }
            outcome = result;
            return true;
        }
    }

    /** 重开一局：清空精灵并恢复模式初始字段（关卡模式恢复该关 ♥ 数）。 */
    public void reset() {
        synchronized (lock) {
            sprites.clear();
            score = 0;
            coins = 0;
            stomps = 0;
            lives = stage != null ? stage.lives() : mode.initialLives();
            elapsedMs = 0;
            logicalMs = 0;
            frameIndex = 0;
            outcome = Outcome.NONE;
            targetReached = false;
            targetReachedFrame = -1;
            endRequested = false;
            coinsCollected.set(0);
        }
    }

    /**
     * 把精灵夹回世界内：左右不出界、上方不穿顶、脚底不穿地。
     * 尺寸取自精灵自身的 width/height。
     */
    public void clampToWorld(Sprite s) {
        if (s == null) {
            return;
        }
        if (s.x < 0) {
            s.x = 0;
        }
        if (s.x > WORLD_WIDTH - s.width) {
            s.x = WORLD_WIDTH - s.width;
        }
        if (s.y < 0) {
            s.y = 0;
            if (s.vy < 0) {
                s.vy = 0;
            }
        }
        if (s.y + s.height > GROUND_TOP) {
            s.y = GROUND_TOP - s.height;
            s.vy = 0;
            s.onGround = true;
        }
    }

    // ===================== 只读访问 =====================

    public GameMode mode() {
        return mode;
    }

    public StageSpec stage() {
        return stage;
    }

    public List<Sprite> sprites() {
        return sprites;
    }

    public int getScore() {
        synchronized (lock) {
            return score;
        }
    }

    /** 本局已拾取金币数。 */
    public int getCoins() {
        synchronized (lock) {
            return coins;
        }
    }

    /** 本局已踩死敌人数。 */
    public int getStomps() {
        synchronized (lock) {
            return stomps;
        }
    }

    /** 兼容旧名：金币数。 */
    public int getPearlsCollected() {
        return coinsCollected.get();
    }

    public int getLives() {
        return lives;
    }

    /** 回合已用时间（毫秒）；无限模式恒为 0。 */
    public double getElapsedMs() {
        return elapsedMs;
    }

    /** 逻辑时钟（毫秒），始终推进。 */
    public double getLogicalMs() {
        return logicalMs;
    }

    public long getFrameIndex() {
        return frameIndex;
    }

    /** 剩余时间（毫秒，不小于 0）；无倒计时模式返回 0。 */
    public double getRemainingMs() {
        if (durationMs <= 0) {
            return 0;
        }
        return Math.max(0, durationMs - elapsedMs);
    }

    /** 本局时限（毫秒）；无倒计时为 0。 */
    public double getDurationMs() {
        return durationMs;
    }

    /** 关卡是否已登记“达标待结算”。 */
    public boolean hasTargetReached() {
        return targetReached;
    }

    /** 达成目标的帧号（用于同帧达标优先判定）；未达标为 -1。 */
    public long getTargetReachedFrame() {
        return targetReachedFrame;
    }

    public Outcome getOutcome() {
        return outcome;
    }

    /**
     * 场上敌人数（含预警中、不含缩壳与已标记死亡）——生成器与同屏上限使用。
     */
    public int liveEnemyCount() {
        int n = 0;
        for (Sprite s : sprites) {
            if (s instanceof Enemy e && e.alive && !e.isShell()) {
                n++;
            }
        }
        return n;
    }

    /**
     * 场上蝙蝠数（含预警中、未死亡）——蝙蝠同屏数量上限（{@link GameConfig#MAX_BATS_ON_SCREEN}）使用。
     */
    public int liveBatCount() {
        int n = 0;
        for (Sprite s : sprites) {
            if (s instanceof Bat b && b.alive) {
                n++;
            }
        }
        return n;
    }

    /** 场上金币数（未拾取）。 */
    public int liveCoinCount() {
        int n = 0;
        for (Sprite s : sprites) {
            if (s instanceof Coin c && c.alive) {
                n++;
            }
        }
        return n;
    }
}
