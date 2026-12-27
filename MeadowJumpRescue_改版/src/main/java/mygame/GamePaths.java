package mygame;

import java.io.IOException;
import java.net.URISyntaxException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.CodeSource;
import java.util.ArrayList;
import java.util.List;
import java.util.stream.Stream;

/**
 * 游戏数据目录（game home）定位：所有存档（coins.txt、audio-settings.txt、skin-*.txt、
 * record-*.txt、progress-levels.txt、rules-seen.txt）与歌单目录 {@code audio/music/} 都放在同一个目录下。
 *
 * <p>为什么不能直接用相对路径：<b>相对路径是按“当前工作目录”解析的</b>，而工作目录未必是游戏目录。
 * 例如在 IntelliJ 里打开整个工作区，模块的运行工作目录往往是外层文件夹，
 * 这时 {@code Path.of("audio/music")} 会找错地方（歌单为空），存档也会散落到外层目录。
 * 这里的做法是找“真正包含 {@code audio/music/} 的那个目录”：</p>
 * <ol>
 *   <li>先用 {@code -Dmjr.home=目录} 或环境变量 {@code MJR_HOME}（便携版 / 调试时强制指定）；</li>
 *   <li>当前工作目录本身就有 {@code audio/music/} → 用它；</li>
 *   <li>从 class 文件所在位置（IDE / Maven 的 {@code target/classes}，或可执行 jar）逐级向上找；</li>
 *   <li>当前工作目录的下一层子目录里找（如工作目录是外层文件夹、工程是它的子目录）；</li>
 *   <li>都找不到歌单目录时，退而求其次找含 {@code pom.xml} 的工程目录，最后才用当前工作目录。</li>
 * </ol>
 * <p>结果缓存一次；游戏运行期间数据目录不再变化。</p>
 */
public final class GamePaths {

    /** 用 {@code -Dmjr.home=目录} 强制指定数据目录（调试 / 探针脚本隔离存档用）。 */
    public static final String HOME_PROPERTY = "mjr.home";
    /** 用环境变量 {@code MJR_HOME} 强制指定数据目录（便携版用）。 */
    public static final String HOME_ENV = "MJR_HOME";
    /** 歌单在游戏目录下的相对位置（与 {@code MusicLibrary.DIR} 一致）。 */
    private static final String MUSIC_DIR = "audio/music";
    /** 向上 / 向下最多探查的层数。 */
    private static final int MAX_WALK = 6;

    private static volatile Path cachedHome;

    private GamePaths() {
        throw new AssertionError("GamePaths is a utility class");
    }

    /** 游戏数据目录（绝对路径，已规范化）。 */
    public static Path home() {
        Path h = cachedHome;
        if (h == null) {
            String override = firstNonBlank(System.getProperty(HOME_PROPERTY), System.getenv(HOME_ENV));
            if (override != null) {
                h = Path.of(override).toAbsolutePath().normalize();
            } else {
                Path cwd = Path.of(System.getProperty("user.dir", ".")).toAbsolutePath().normalize();
                h = resolveHome(cwd, codeLocation());
            }
            cachedHome = h;
        }
        return h;
    }

    /** 数据目录下的文件（如 {@code GamePaths.of("coins.txt")}）。 */
    public static Path of(String name) {
        return home().resolve(name);
    }

    /** 相对路径按游戏数据目录解析；绝对路径原样返回。 */
    public static Path resolve(Path path) {
        if (path == null || path.isAbsolute()) {
            return path;
        }
        return home().resolve(path);
    }

    /** 强制重新定位（仅测试 / 探针用：清掉缓存后下次 {@link #home()} 重新计算）。 */
    public static void resetCache() {
        cachedHome = null;
    }

    /**
     * 纯定位逻辑（不读系统属性，方便单测）：按“工作目录 → class 位置向上 → 工作目录下一层 → 含 pom.xml 的工程目录”
     * 的顺序找数据目录，都找不到时返回 {@code cwd}。
     *
     * @param cwd          当前工作目录（可为 null）
     * @param codeLocation class 文件所在目录或 jar 文件路径（可为 null）
     */
    static Path resolveHome(Path cwd, Path codeLocation) {
        if (cwd != null && hasMusicDir(cwd)) {
            return cwd;
        }
        Path start = startDir(codeLocation);
        Path found = walkUp(start, true);
        if (found != null) {
            return found;
        }
        if (cwd != null) {
            // 工作目录的下一层子目录（外层文件夹当工作目录时，工程就在它下面）
            List<Path> children = new ArrayList<>();
            try (Stream<Path> s = Files.list(cwd)) {
                s.filter(Files::isDirectory).forEach(children::add);
            } catch (IOException | RuntimeException ignored) {
                // 列目录失败：跳过这一步
            }
            children.sort(null);
            for (Path child : children) {
                if (hasMusicDir(child)) {
                    return child;
                }
            }
        }
        // 歌单目录被删时的兜底：含 pom.xml 的工程目录，保证存档仍落在工程里而不是散落到外层
        Path module = walkUp(start, false);
        if (module != null) {
            return module;
        }
        return cwd;
    }

    /** 从起始目录逐级向上找：{@code musicOnly=true} 找含 audio/music 的目录，否则找含 pom.xml 的目录。 */
    private static Path walkUp(Path start, boolean musicOnly) {
        Path dir = start;
        for (int i = 0; dir != null && i < MAX_WALK; i++, dir = dir.getParent()) {
            if (musicOnly ? hasMusicDir(dir) : Files.isRegularFile(dir.resolve("pom.xml"))) {
                return dir;
            }
        }
        return null;
    }

    /** class 位置的起始目录：目录就用自身，jar 文件就用它所在的目录。 */
    private static Path startDir(Path codeLocation) {
        if (codeLocation == null) {
            return null;
        }
        return Files.isDirectory(codeLocation) ? codeLocation : codeLocation.getParent();
    }

    private static boolean hasMusicDir(Path dir) {
        return dir != null && Files.isDirectory(dir.resolve(MUSIC_DIR));
    }

    /** 本类被加载的位置（{@code target/classes/} 目录，或可执行 jar 文件）；取不到返回 null。 */
    private static Path codeLocation() {
        try {
            CodeSource src = GamePaths.class.getProtectionDomain().getCodeSource();
            if (src != null && src.getLocation() != null) {
                return Path.of(src.getLocation().toURI());
            }
        } catch (URISyntaxException | RuntimeException e) {
            // 取不到位置（含 SecurityException）：退回按工作目录判断
        }
        return null;
    }

    private static String firstNonBlank(String a, String b) {
        if (a != null && !a.isBlank()) {
            return a.trim();
        }
        if (b != null && !b.isBlank()) {
            return b.trim();
        }
        return null;
    }
}
