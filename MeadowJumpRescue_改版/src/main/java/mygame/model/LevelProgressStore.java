package mygame.model;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.function.Consumer;
import java.util.logging.Level;
import java.util.logging.Logger;

/**
 * 关卡进度存档 {@code progress-levels.txt}（表 11）：
 *
 * <pre>
 * DEEPREEF 2
 * unlocked 3
 * 1 3 42 31.5
 * 2 2 55 38.0
 * </pre>
 *
 * <p>写法：先写到同目录临时文件，再原子替换；失败时保留旧档并通过 notifier 提示。
 * 读法：解析失败或字段越界时把文件改名为 {@code .corrupt} 隔离，通知玩家后用默认进度继续，
 * 口径与 {@link HighScoreStore} 保持一致。</p>
 */
public class LevelProgressStore {

    /** 存档魔数（格式版本 2）。 */
    public static final String MAGIC = "DEEPREEF 2";
    /** 默认存档文件名。 */
    public static final String DEFAULT_FILE = "progress-levels.txt";

    private static final Logger LOG = Logger.getLogger("mygame.model.LevelProgressStore");

    private final Path file;
    private Consumer<String> notifier = message -> LOG.warning(message);

    public LevelProgressStore() {
        this(Path.of(DEFAULT_FILE));
    }

    public LevelProgressStore(String path) {
        this(Path.of(path));
    }

    public LevelProgressStore(Path file) {
        if (file == null) {
            throw new IllegalArgumentException("progress file path must not be null");
        }
        this.file = file;
    }

    /** 注入“如何告知玩家”，模型本身不弹窗。 */
    public void setNotifier(Consumer<String> n) {
        this.notifier = n == null ? message -> { } : n;
    }

    public Path file() {
        return file;
    }

    /** 坏档隔离后的路径：原文件名后追加 .corrupt。 */
    public Path corruptFile() {
        return file.resolveSibling(file.getFileName() + ".corrupt");
    }

    // ===================== 序列化 =====================

    /** 把进度格式化为多行文本（每关一行：关号 星数 金币 用时秒）。 */
    public static String format(LevelProgress p) {
        StringBuilder sb = new StringBuilder();
        sb.append(MAGIC).append('\n');
        sb.append("unlocked ").append(p.unlocked()).append('\n');
        for (int n = 1; n <= LevelProgress.COUNT; n++) {
            int stars = p.starsOf(n);
            int coins = p.bestCoinsOf(n);
            double time = p.bestTimeOf(n);
            if (stars == 0 && coins == 0 && time <= 0) {
                continue;
            }
            sb.append(n).append(' ').append(stars).append(' ').append(coins).append(' ')
                    .append(String.format(java.util.Locale.ROOT, "%.1f", time)).append('\n');
        }
        return sb.toString();
    }

    /**
     * 纯解析：校验魔数、unlocked 与每关记录范围。
     *
     * @throws InvalidSaveFileException 任意一项不合法
     */
    public static LevelProgress parse(String text) throws InvalidSaveFileException {
        if (text == null) {
            throw new InvalidSaveFileException("progress text is null");
        }
        List<String> lines = text.lines().map(String::trim).filter(line -> !line.isEmpty()).toList();
        if (lines.isEmpty()) {
            throw new InvalidSaveFileException("progress file is empty");
        }
        if (!MAGIC.equals(lines.get(0))) {
            throw new InvalidSaveFileException("bad magic header: " + lines.get(0));
        }
        if (lines.size() < 2) {
            throw new InvalidSaveFileException("missing unlocked line");
        }
        String unlockLine = lines.get(1);
        if (!unlockLine.startsWith("unlocked ")) {
            throw new InvalidSaveFileException("bad unlocked line: " + unlockLine);
        }
        int unlocked;
        try {
            unlocked = Integer.parseInt(unlockLine.substring("unlocked ".length()).trim());
        } catch (NumberFormatException e) {
            throw new InvalidSaveFileException("unlocked is not a number: " + unlockLine, e);
        }
        if (unlocked < 1 || unlocked > LevelProgress.COUNT) {
            throw new InvalidSaveFileException("unlocked out of range: " + unlocked);
        }

        int[] stars = new int[LevelProgress.COUNT];
        int[] coins = new int[LevelProgress.COUNT];
        double[] times = new double[LevelProgress.COUNT];
        Set<Integer> seen = new HashSet<>();
        for (int i = 2; i < lines.size(); i++) {
            String line = lines.get(i);
            String[] parts = line.split("\\s+");
            if (parts.length != 4) {
                throw new InvalidSaveFileException("bad record line: " + line);
            }
            final int stage, starCount, coinCount;
            final double timeSec;
            try {
                stage = Integer.parseInt(parts[0]);
                starCount = Integer.parseInt(parts[1]);
                coinCount = Integer.parseInt(parts[2]);
                timeSec = Double.parseDouble(parts[3]);
            } catch (NumberFormatException e) {
                throw new InvalidSaveFileException("non-numeric field in record line: " + line, e);
            }
            if (stage < 1 || stage > LevelProgress.COUNT) {
                throw new InvalidSaveFileException("stage out of range: " + stage);
            }
            if (!seen.add(stage)) {
                throw new InvalidSaveFileException("duplicate stage record: " + stage);
            }
            if (starCount < 0 || starCount > 3) {
                throw new InvalidSaveFileException("stars out of range: " + starCount);
            }
            if (coinCount < 0) {
                throw new InvalidSaveFileException("coins must not be negative: " + coinCount);
            }
            if (Double.isNaN(timeSec) || Double.isInfinite(timeSec) || timeSec < 0) {
                throw new InvalidSaveFileException("time must be a non-negative number: " + parts[3]);
            }
            stars[stage - 1] = starCount;
            coins[stage - 1] = coinCount;
            times[stage - 1] = LevelProgress.round1(timeSec);
        }
        return new LevelProgress(unlocked, stars, coins, times);
    }

    // ===================== 读写策略 =====================

    /** 读取进度；文件不存在返回默认进度（unlocked=1）。 */
    public LevelProgress load() throws IOException, InvalidSaveFileException {
        if (!Files.exists(file)) {
            return new LevelProgress();
        }
        return parse(Files.readString(file, StandardCharsets.UTF_8));
    }

    /** 游戏策略：坏档隔离为 .corrupt 并通知，然后用默认进度继续。 */
    public LevelProgress loadOrFresh() {
        try {
            return load();
        } catch (InvalidSaveFileException e) {
            quarantine();
            notifier.accept("Your level progress could not be read (" + e.getMessage()
                    + "). Starting fresh with only stage 1 unlocked.");
            return new LevelProgress();
        } catch (IOException e) {
            LOG.log(Level.WARNING, "could not read level progress file " + file, e);
            return new LevelProgress();
        }
    }

    /**
     * 保存进度：同目录临时文件 + 原子替换；失败保留旧档并通知。
     *
     * @return true 表示写入成功
     */
    public boolean save(LevelProgress progress) {
        if (progress == null) {
            return false;
        }
        Path tmp = file.resolveSibling(file.getFileName() + ".tmp");
        try {
            Path parent = file.toAbsolutePath().getParent();
            if (parent != null) {
                Files.createDirectories(parent);
            }
            Files.writeString(tmp, format(progress), StandardCharsets.UTF_8);
            try {
                Files.move(tmp, file, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);
            } catch (AtomicMoveNotSupportedException e) {
                Files.move(tmp, file, StandardCopyOption.REPLACE_EXISTING);
            }
            return true;
        } catch (IOException e) {
            LOG.log(Level.WARNING, "could not save level progress to " + file, e);
            try {
                Files.deleteIfExists(tmp);
            } catch (IOException ignored) {
                // 清临时文件失败不覆盖原始失败原因
            }
            notifier.accept("Could not save level progress; previous save kept.");
            return false;
        }
    }

    /** 把坏档改名隔离，避免下次启动再次读到它。 */
    private void quarantine() {
        try {
            Files.move(file, corruptFile(), StandardCopyOption.REPLACE_EXISTING);
        } catch (IOException e) {
            LOG.log(Level.WARNING, "could not quarantine broken progress file " + file, e);
        }
    }

    /** 方便测试：返回各关记录摘要。 */
    public static List<String> describe(LevelProgress p) {
        List<String> out = new ArrayList<>();
        for (int n = 1; n <= LevelProgress.COUNT; n++) {
            out.add(n + ": stars=" + p.starsOf(n) + ", coins=" + p.bestCoinsOf(n)
                    + ", time=" + p.bestTimeOf(n));
        }
        return out;
    }
}
