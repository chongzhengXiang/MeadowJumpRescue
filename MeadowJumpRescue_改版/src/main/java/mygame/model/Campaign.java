package mygame.model;

/**
 * 关卡流程（表 9）：串联一局关卡——{@code start(n)} / {@code onCleared()} / {@code retry()} / {@code isFinished()}，
 * 每关新建一个 {@link GameState}。
 *
 * <p>过关结算时调用 {@link #onCleared(int, int, int, double)}：写入进度（解锁下一关 + 刷新最优记录）
 * 并落盘。重打已通关卡不会清空解锁与历史最优。</p>
 */
public class Campaign {

    private final LevelProgressStore store;
    private LevelProgress progress;
    private int currentStage = 1;

    public Campaign(LevelProgressStore store) {
        if (store == null) {
            throw new IllegalArgumentException("store must not be null");
        }
        this.store = store;
        this.progress = store.loadOrFresh();
    }

    /** 已加载的进度（可读取，不应直接修改）。 */
    public LevelProgress progress() {
        return progress;
    }

    public LevelProgressStore store() {
        return store;
    }

    public int currentStage() {
        return currentStage;
    }

    /**
     * 开始第 n 关：返回该关规格，并记录为当前关。
     *
     * @throws IllegalArgumentException 关号越界或尚未解锁
     */
    public StageSpec start(int stageNumber) {
        if (stageNumber < 1 || stageNumber > LevelCatalog.STAGE_COUNT) {
            throw new IllegalArgumentException("stage number out of range: " + stageNumber);
        }
        if (!progress.isUnlocked(stageNumber)) {
            throw new IllegalArgumentException("stage " + stageNumber + " is locked");
        }
        currentStage = stageNumber;
        return LevelCatalog.stage(stageNumber);
    }

    /**
     * 重试当前关（不扣进度、不改记录）。
     */
    public StageSpec retry() {
        return start(currentStage);
    }

    /**
     * 过关结算：按结算瞬间成绩记录并解锁下一关，写入存档。
     *
     * @return true 表示存档写入成功（失败时保留旧档，内存进度仍更新）
     */
    public boolean onCleared(int stars, int coins, double timeSec) {
        return onCleared(currentStage, stars, coins, timeSec);
    }

    /** 指定关号的过关结算（用于界面层拿到结算结果后调用）。 */
    public boolean onCleared(int stageNumber, int stars, int coins, double timeSec) {
        progress.recordClear(stageNumber, stars, coins, timeSec);
        return store.save(progress);
    }

    /** 五关是否全部通过（总评入口）。 */
    public boolean isFinished() {
        return progress.allCleared();
    }

    /** 下一关编号；若当前已是第 5 关则返回 0。 */
    public int nextStageNumber() {
        return currentStage < LevelCatalog.STAGE_COUNT ? currentStage + 1 : 0;
    }
}
