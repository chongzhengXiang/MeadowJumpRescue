package mygame.model;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.List;
import java.util.function.Consumer;
import java.util.logging.Level;
import java.util.logging.Logger;

/**
 * 最高分存档：纯模型实现，坏档隔离，不弹窗。
 *
 * <p>存档格式只有两行：</p>
 * <pre>
 * DEEPREEF 1
 * 120
 * </pre>
 * <p>第一行是魔数（版本），第二行是非负整数分数。</p>
 *
 * <p>三层结构：{@link #parse(String)} 只做纯解析；{@link #load()} 传播异常；
 * {@link #loadOrFresh()} 是游戏策略——坏档改名为 {@code .corrupt} 隔离，
 * 再通过注入的 {@code notifier} 通知视图，模型本身不弹窗。</p>
 */
public class HighScoreStore {

    /** 默认存档文件名。 */
    public static final String DEFAULT_FILE = "highscore.txt";
    /** 存档魔数与版本号。 */
    public static final String MAGIC = "DEEPREEF 1";

    private static final Logger LOG = Logger.getLogger("mygame.model.HighScoreStore");

    /** 存档文件路径。 */
    private final Path file;
    /** 通知回调：默认写日志，视图可注入自己的提示方式。 */
    private Consumer<String> notifier = message -> LOG.warning(message);

    public HighScoreStore() {
        this(DEFAULT_FILE);
    }

    public HighScoreStore(String path) {
        this(Path.of(path));
    }

    public HighScoreStore(Path file) {
        if (file == null) {
            throw new IllegalArgumentException("save file path must not be null");
        }
        this.file = file;
    }

    /** 注入“如何告知玩家”，模型不直接操作界面。 */
    public void setNotifier(Consumer<String> n) {
        this.notifier = n == null ? message -> { } : n;
    }

    public Path file() {
        return file;
    }

    /** 坏档隔离后的路径：原文件名后面追加 .corrupt。 */
    public Path corruptFile() {
        return file.resolveSibling(file.getFileName() + ".corrupt");
    }

    /**
     * 纯解析：逐项校验魔数、行数与分数范围。
     *
     * @throws InvalidSaveFileException 任意一项不合法
     */
    public static int parse(String text) throws InvalidSaveFileException {
        if (text == null) {
            throw new InvalidSaveFileException("save text is null");
        }
        List<String> lines = text.lines().map(String::trim).filter(line -> !line.isEmpty()).toList();
        if (lines.isEmpty()) {
            throw new InvalidSaveFileException("save file is empty");
        }
        if (!MAGIC.equals(lines.get(0))) {
            throw new InvalidSaveFileException("bad magic header: " + lines.get(0));
        }
        if (lines.size() != 2) {
            throw new InvalidSaveFileException("expected exactly 2 lines, found " + lines.size());
        }
        String scoreText = lines.get(1);
        final int value;
        try {
            value = Integer.parseInt(scoreText);
        } catch (NumberFormatException e) {
            throw new InvalidSaveFileException("score is not a number: " + scoreText, e);
        }
        if (value < 0) {
            throw new InvalidSaveFileException("score must not be negative: " + value);
        }
        return value;
    }

    /** 读取存档；文件不存在返回 0，其余异常向上传播。 */
    public int load() throws IOException, InvalidSaveFileException {
        if (!Files.exists(file)) {
            return 0;
        }
        return parse(Files.readString(file, StandardCharsets.UTF_8));
    }

    /** 游戏策略：坏档隔离为 .corrupt 并通过 notifier 通知，然后从 0 开始。 */
    public int loadOrFresh() {
        try {
            return load();
        } catch (InvalidSaveFileException e) {
            quarantine();
            notifier.accept("Your saved high score could not be read (" + e.getMessage() + "). Starting fresh with 0.");
            return 0;
        } catch (IOException e) {
            LOG.log(Level.WARNING, "could not read high score file " + file, e);
            return 0;
        }
    }

    /** 保存最高分：吞掉 IO 异常，只记日志，不影响游戏继续运行。 */
    public void saveQuietly(int score) {
        int safe = Math.max(0, score);
        try {
            Path parent = file.toAbsolutePath().getParent();
            if (parent != null) {
                Files.createDirectories(parent);
            }
            Files.writeString(file, MAGIC + System.lineSeparator() + safe + System.lineSeparator(),
                    StandardCharsets.UTF_8);
        } catch (IOException e) {
            LOG.log(Level.WARNING, "could not save high score to " + file, e);
        }
    }

    /** 把坏档改名隔离，避免下次启动再次读到它。 */
    private void quarantine() {
        try {
            Files.move(file, corruptFile(), StandardCopyOption.REPLACE_EXISTING);
        } catch (IOException e) {
            LOG.log(Level.WARNING, "could not quarantine broken save file " + file, e);
        }
    }
}
