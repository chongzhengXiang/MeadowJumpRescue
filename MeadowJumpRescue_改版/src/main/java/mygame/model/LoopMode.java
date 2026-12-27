package mygame.model;

import java.util.Locale;

/**
 * 音乐播放器的循环方式（模型层只存语义，中文名称由界面层决定）。
 */
public enum LoopMode {
    /** 单曲循环。 */
    ONE,
    /** 列表循环（播完最后一首回到第一首）。 */
    ALL,
    /** 随机播放（不连续播同一首）。 */
    SHUFFLE;

    /** 循环切换到下一种模式。 */
    public LoopMode next() {
        LoopMode[] v = values();
        return v[(ordinal() + 1) % v.length];
    }

    /** 存档里使用的英文小写标识。 */
    public String id() {
        return name().toLowerCase(Locale.ROOT);
    }

    /** 从存档标识解析；不认识返回 null。 */
    public static LoopMode fromId(String id) {
        if (id == null) {
            return null;
        }
        return switch (id.trim().toLowerCase(Locale.ROOT)) {
            case "one" -> ONE;
            case "all" -> ALL;
            case "shuffle" -> SHUFFLE;
            default -> null;
        };
    }
}
