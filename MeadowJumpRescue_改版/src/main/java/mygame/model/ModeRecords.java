package mygame.model;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.EnumMap;
import java.util.Map;

/**
 * 三种非关卡模式的最高记录（表 11）：
 * <ul>
 *   <li>{@code record-timed.txt}：限时模式最多金币；</li>
 *   <li>{@code record-survival.txt}：生存模式最长存活秒数（整秒）；</li>
 *   <li>{@code record-endless.txt}：无限模式最多金币。</li>
 * </ul>
 *
 * <p>底层复用未修改的 {@link HighScoreStore}（魔数 {@code DEEPREEF 1} + 一行整数）。
 * “严格更优才刷新”：相等不算新纪录；无历史文件时首局成绩即建档并算新纪录。</p>
 */
public class ModeRecords {

    private final Map<GameMode, HighScoreStore> stores = new EnumMap<>(GameMode.class);
    private final Map<GameMode, Integer> best = new EnumMap<>(GameMode.class);

    /** 记录文件放在当前工作目录（游戏根目录）。 */
    public ModeRecords() {
        this(Path.of("."));
    }

    /** 指定目录（测试用 @TempDir）。 */
    public ModeRecords(Path dir) {
        if (dir == null) {
            throw new IllegalArgumentException("directory must not be null");
        }
        for (GameMode mode : new GameMode[]{GameMode.TIMED, GameMode.SURVIVAL, GameMode.ENDLESS}) {
            HighScoreStore store = new HighScoreStore(dir.resolve(mode.recordFile()));
            stores.put(mode, store);
            best.put(mode, store.loadOrFresh());
        }
    }

    /** 设置三个存档的“告知玩家”回调（坏档隔离提示）。 */
    public void setNotifier(java.util.function.Consumer<String> notifier) {
        for (HighScoreStore store : stores.values()) {
            store.setNotifier(notifier);
        }
    }

    /** 该模式的最高记录；关卡模式请使用 {@link LevelProgress}。 */
    public int best(GameMode mode) {
        Integer v = best.get(mode);
        if (v == null) {
            throw new IllegalArgumentException("no plain record for mode: " + mode);
        }
        return v;
    }

    /**
     * 提交一次成绩：仅在严格优于历史值（或无历史文件的首局）时覆盖存档。
     *
     * @return true 表示刷新了纪录（界面显示“新纪录”）
     */
    public boolean submit(GameMode mode, int value) {
        HighScoreStore store = stores.get(mode);
        if (store == null) {
            throw new IllegalArgumentException("no plain record for mode: " + mode);
        }
        int safe = Math.max(0, value);
        boolean first = !Files.exists(store.file());
        boolean isNew = first || safe > best.get(mode);
        if (isNew) {
            store.saveQuietly(safe);
            best.put(mode, safe);
        }
        return isNew;
    }

    /** 某个模式的记录文件路径（日志 / 测试用）。 */
    public Path fileOf(GameMode mode) {
        return stores.get(mode).file();
    }
}
