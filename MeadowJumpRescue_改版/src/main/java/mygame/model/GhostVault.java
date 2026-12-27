package mygame.model;

import java.nio.file.Path;
import java.util.function.Consumer;
import java.util.logging.Logger;

/**
 * 幽灵轨迹归档：把「哪个模式 / 哪一关」映射到一份 {@code ghost-<key>.txt} 存档。
 *
 * <p>键的约定（由界面层给出，本类只负责校验与落盘）：</p>
 * <ul>
 *   <li>非关卡模式：{@code timed} / {@code survival} / {@code endless}；</li>
 *   <li>关卡模式：{@code level-1} … {@code level-5}；</li>
 *   <li>双人闯关：{@code coop-1-0} / {@code coop-1-1} …（关号 + 玩家下标）。</li>
 * </ul>
 *
 * <p>每个键各自独立存档、各自坏档隔离：某个模式的幽灵坏了不影响其它模式。</p>
 */
public class GhostVault {

    private static final Logger LOG = Logger.getLogger("mygame.model.GhostVault");

    private final Path dir;
    private Consumer<String> notifier = message -> LOG.warning(message);

    public GhostVault(Path dir) {
        if (dir == null) {
            throw new IllegalArgumentException("ghost directory must not be null");
        }
        this.dir = dir;
    }

    /** 注入坏档提示回调（转给每个存档）。 */
    public void setNotifier(Consumer<String> n) {
        this.notifier = n == null ? message -> { } : n;
    }

    /** 某个键对应的存档路径：{@code <dir>/ghost-<key>.txt}。 */
    public Path fileOf(String key) {
        return dir.resolve("ghost-" + sanitize(key) + ".txt");
    }

    /** 读取某个键的幽灵轨迹；没有存档或坏档时返回空轨迹（坏档会被隔离）。 */
    public GhostTrace load(String key) {
        GhostStore store = new GhostStore(fileOf(key));
        store.setNotifier(notifier);
        return store.loadOrEmpty();
    }

    /** 保存某个键的幽灵轨迹；空轨迹直接跳过（不产生空文件）。 */
    public void save(String key, GhostTrace trace) {
        if (trace == null || trace.isEmpty()) {
            return;
        }
        GhostStore store = new GhostStore(fileOf(key));
        store.setNotifier(notifier);
        store.saveQuietly(trace);
    }

    /** 键只允许小写字母、数字与连字符，避免路径穿越与文件名意外。 */
    private static String sanitize(String key) {
        if (key == null || key.isEmpty()) {
            throw new IllegalArgumentException("ghost key must not be empty");
        }
        for (int i = 0; i < key.length(); i++) {
            char c = key.charAt(i);
            boolean ok = (c >= 'a' && c <= 'z') || (c >= '0' && c <= '9') || c == '-';
            if (!ok) {
                throw new IllegalArgumentException("invalid ghost key: " + key);
            }
        }
        return key;
    }
}
