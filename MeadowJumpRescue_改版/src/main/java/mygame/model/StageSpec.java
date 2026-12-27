package mygame.model;

import java.util.Collections;
import java.util.EnumMap;
import java.util.Map;

/**
 * 单关参数（record，表 9）：编号、名称、布局 id、目标类型与数量、时限、♥ 数、
 * 金币星门槛、金币总投放、敌人配额、刷怪间隔与同屏上限、速度系数、石球数。
 */
public record StageSpec(
        int number,
        String name,
        int layoutId,
        StageGoal goal,
        int goalCount,
        int timeLimitSeconds,
        int lives,
        int coinStarMin,
        int coinTotal,
        Map<EnemyKind, Integer> quota,
        int maxOnScreen,
        int spawnIntervalMs,
        double speedScale,
        int ballCount) {

    public StageSpec {
        if (number < 1 || number > LevelCatalog.STAGE_COUNT) {
            throw new IllegalArgumentException("stage number out of range: " + number);
        }
        if (name == null || name.isBlank()) {
            throw new IllegalArgumentException("stage name must not be blank");
        }
        if (goal == null) {
            throw new IllegalArgumentException("goal must not be null");
        }
        if (goalCount <= 0 || timeLimitSeconds <= 0 || lives <= 0) {
            throw new IllegalArgumentException("goalCount/lives/timeLimitSeconds must be positive");
        }
        if (coinStarMin < 0 || coinTotal < 0 || maxOnScreen < 0 || spawnIntervalMs < 0
                || speedScale <= 0 || ballCount < 0) {
            throw new IllegalArgumentException("invalid stage parameter");
        }
        // 防御性拷贝：按枚举顺序保存，外部不可修改
        EnumMap<EnemyKind, Integer> copy = new EnumMap<>(EnemyKind.class);
        if (quota != null) {
            for (Map.Entry<EnemyKind, Integer> e : quota.entrySet()) {
                if (e.getKey() == null || e.getValue() == null || e.getValue() < 0) {
                    throw new IllegalArgumentException("invalid quota entry: " + e);
                }
                if (e.getValue() > 0) {
                    copy.put(e.getKey(), e.getValue());
                }
            }
        }
        quota = Collections.unmodifiableMap(copy);
    }

    /** 敌人配额总数（共几只）。 */
    public int quotaTotal() {
        int sum = 0;
        for (int v : quota.values()) {
            sum += v;
        }
        return sum;
    }

    /** 指定障碍种类的配额（没有则为 0）。 */
    public int quotaOf(EnemyKind kind) {
        return quota.getOrDefault(kind, 0);
    }

    /** 目标进度文案，例如“金币 3/8”“踩敌 1/4”。 */
    public String progressText(int coins, int stomps) {
        int current = goal == StageGoal.STOMP_ENEMIES ? stomps : coins;
        return goal.shortLabel() + " " + Math.min(current, goalCount) + "/" + goalCount;
    }

    /** 目标说明文案，例如“吃到 6 枚金币”。 */
    public String goalText() {
        return goal == StageGoal.STOMP_ENEMIES
                ? "踩死 " + goalCount + " 只敌人"
                : "吃到 " + goalCount + " 枚金币";
    }
}
