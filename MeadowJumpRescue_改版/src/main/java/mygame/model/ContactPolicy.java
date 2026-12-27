package mygame.model;

/**
 * 碰敌策略（三值枚举）：控制器只在“碰敌处理”这一处读取它。
 */
public enum ContactPolicy {
    /** 限时 / 无限：击退 18px + 硬直 0.2s，同时获得 0.6s 无敌（同帧起算、重叠）。 */
    KNOCKBACK,
    /** 生存：立即失去 1 颗爱心并回出生点复活，1.5s 无敌；不进入硬直。 */
    DRAIN_RESPAWN,
    /** 关卡：原地扣 1 颗爱心、击退 18px + 硬直 0.2s，同时获得 1.5s 无敌（与硬直重叠），不传回出生点。 */
    DRAIN_IN_PLACE
}
