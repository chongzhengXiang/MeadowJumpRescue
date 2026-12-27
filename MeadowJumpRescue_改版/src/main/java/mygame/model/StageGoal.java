package mygame.model;

/**
 * 关卡过关目标（表 2 / 表 9）：本版只用两类，{@link #SURVIVE} 仅预留不启用。
 */
public enum StageGoal {
    /** 时限内拾取指定数量的金币。 */
    COLLECT_COINS("吃金币", "金币"),
    /** 时限内踩死指定数量的敌人。 */
    STOMP_ENEMIES("踩死敌人", "踩敌"),
    /** 预留：生存指定时间（本版不启用）。 */
    SURVIVE("生存", "存活");

    private final String label;
    private final String shortLabel;

    StageGoal(String label, String shortLabel) {
        this.label = label;
        this.shortLabel = shortLabel;
    }

    public String label() {
        return label;
    }

    public String shortLabel() {
        return shortLabel;
    }
}
