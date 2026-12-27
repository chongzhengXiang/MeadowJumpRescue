package mygame.model;

import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;

/**
 * 关卡敌人配额：按种类记录剩余可生成数量；生成器消耗、控制器在
 * “预警结束落点与玩家重叠被取消”或“超同屏上限丢弃”时归还。
 *
 * <p>非关卡模式配额为“无限”，{@link #unlimited()} 为 true。</p>
 */
public class SpawnQuota {

    private final boolean unlimited;
    private final EnumMap<EnemyKind, Integer> remaining = new EnumMap<>(EnemyKind.class);

    /** 无限配额（限时/生存/无限模式）。 */
    public SpawnQuota() {
        this.unlimited = true;
    }

    /** 按关卡配额表构造。 */
    public SpawnQuota(Map<EnemyKind, Integer> quota) {
        this.unlimited = false;
        for (EnemyKind k : EnemyKind.values()) {
            remaining.put(k, quota == null ? 0 : Math.max(0, quota.getOrDefault(k, 0)));
        }
    }

    public synchronized boolean unlimited() {
        return unlimited;
    }

    /** 剩余可用数量；无限配额返回 Integer.MAX_VALUE。 */
    public synchronized int remaining(EnemyKind kind) {
        if (unlimited) {
            return Integer.MAX_VALUE;
        }
        return remaining.getOrDefault(kind, 0);
    }

    /** 尚未用尽的障碍种类（保持枚举顺序）。 */
    public synchronized List<EnemyKind> available() {
        List<EnemyKind> out = new ArrayList<>();
        if (unlimited) {
            return out;
        }
        for (EnemyKind k : EnemyKind.values()) {
            if (remaining.getOrDefault(k, 0) > 0) {
                out.add(k);
            }
        }
        return out;
    }

    /** 是否全部用尽（无限配额永远为 false）。 */
    public synchronized boolean exhausted() {
        return !unlimited && available().isEmpty();
    }

    /** 取用一只：成功扣减并返回 true；无限配额恒成功。 */
    public synchronized boolean take(EnemyKind kind) {
        if (unlimited) {
            return true;
        }
        int left = remaining.getOrDefault(kind, 0);
        if (left <= 0) {
            return false;
        }
        remaining.put(kind, left - 1);
        return true;
    }

    /** 归还一只（取消生成 / 超限丢弃）。 */
    public synchronized void giveBack(EnemyKind kind) {
        if (unlimited || kind == null) {
            return;
        }
        remaining.merge(kind, 1, Integer::sum);
    }

    /** 某类剩余配额快照（测试用）。 */
    public synchronized Map<EnemyKind, Integer> snapshotRemaining() {
        return new EnumMap<>(remaining);
    }
}
