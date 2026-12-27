package mygame.model;

/**
 * 四类生物障碍的种类标识（石球 Ball 独立，不属于 Enemy）。
 */
public enum EnemyKind {
    BAT("小蝙蝠"),
    TURTLE("乌龟"),
    SLIME("史莱姆"),
    HEDGEHOG("刺猬");

    private final String displayName;

    EnemyKind(String displayName) {
        this.displayName = displayName;
    }

    public String displayName() {
        return displayName;
    }

    /** 该障碍是否可被从上方踩踏击杀（刺猬不可踩）。 */
    public boolean stompable() {
        return this != HEDGEHOG;
    }
}
