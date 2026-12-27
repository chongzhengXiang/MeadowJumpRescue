package mygame.model;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.function.Consumer;
import java.util.logging.Level;
import java.util.logging.Logger;

/**
 * 双人闯关进度存档 {@code coop-progress.txt}：与其它存档同风格（魔数 + 纯文本 + 坏档隔离 + 原子写入）。
 *
 * <pre>
 * DEEPREEF 1
 * level 1 stars 2 time 41.3 crystals 3
 * </pre>
 *
 * <p>每个已通关关卡一行，字段顺序固定：关号、星数（0~3）、最快用时秒（≥0）、最多晶石数（≥0）。
 * 读取时任何一行不合法都按坏档处理：改名为 {@code .corrupt} 并通过 notifier 提示，然后从空进度开始。</p>
 */
public class CoopProgressStore {

    /** 默认存档文件名。 */
    public static final String DEFAULT_FILE = "coop-progress.txt";
    /** 存档魔数（版本号）。 */
    public static final String MAGIC = "DEEPREEF 1";

    private static final Logger LOG = Logger.getLogger("mygame.model.CoopProgressStore");

    private final Path file;
    private Consumer<String> notifier = message -> LOG.warning(message);

    public CoopProgressStore() {
        this(DEFAULT_FILE);
    }

    public CoopProgressStore(String path) {
        this(Path.of(path));
    }

    public CoopProgressStore(Path file) {
        if (file == null) {
            throw new IllegalArgumentException("coop progress file path must not be null");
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

    /** 把进度格式化为多行文本。 */
    public static String format(CoopProgress p) {
        StringBuilder sb = new StringBuilder();
        sb.append(MAGIC).append('\n');
        for (int n = 1; n <= CoopCatalog.LEVEL_COUNT; n++) {
            int stars = p.starsOf(n);
            double time = p.bestTimeOf(n);
            int crystals = p.bestCrystalsOf(n);
            if (stars == 0 && time <= 0 && crystals == 0) {
                continue;
            }
            sb.append("level ").append(n)
                    .append(" stars ").append(stars)
                    .append(" time ").append(String.format(Locale.ROOT, "%.1f", time))
                    .append(" crystals ").append(crystals)
                    .append('\n');
        }
        return sb.toString();
    }

    /**
     * 纯解析：校验魔数、字段顺序、取值范围与重复关号。
     *
     * @throws InvalidSaveFileException 任意一处不合法
     */
    public static CoopProgress parse(String text) throws InvalidSaveFileException {
        if (text == null) {
            throw new InvalidSaveFileException("coop progress text is null");
        }
        List<String> lines = text.lines().map(String::trim).filter(line -> !line.isEmpty()).toList();
        if (lines.isEmpty()) {
            throw new InvalidSaveFileException("coop progress file is empty");
        }
        if (!MAGIC.equals(lines.get(0))) {
            throw new InvalidSaveFileException("bad magic header: " + lines.get(0));
        }
        CoopProgress out = new CoopProgress();
        Set<Integer> seen = new HashSet<>();
        for (int i = 1; i < lines.size(); i++) {
            String[] t = lines.get(i).split("\\s+");
            String where = "line " + (i + 1);
            if (t.length != 8 || !"level".equals(t[0]) || !"stars".equals(t[2])
                    || !"time".equals(t[4]) || !"crystals".equals(t[6])) {
                throw new InvalidSaveFileException("bad record format at " + where + ": " + lines.get(i));
            }
            int level;
            int stars;
            double time;
            int crystals;
            try {
                level = Integer.parseInt(t[1]);
                stars = Integer.parseInt(t[3]);
                time = Double.parseDouble(t[5]);
                crystals = Integer.parseInt(t[7]);
            } catch (NumberFormatException e) {
                throw new InvalidSaveFileException("non-numeric field at " + where, e);
            }
            if (level < 1 || level > CoopCatalog.LEVEL_COUNT) {
                throw new InvalidSaveFileException("level out of range at " + where + ": " + level);
            }
            if (stars < 0 || stars > CoopCatalog.STARS_PER_LEVEL) {
                throw new InvalidSaveFileException("stars out of range at " + where + ": " + stars);
            }
            if (!Double.isFinite(time) || time < 0) {
                throw new InvalidSaveFileException("invalid time at " + where + ": " + time);
            }
            if (crystals < 0) {
                throw new InvalidSaveFileException("crystals out of range at " + where + ": " + crystals);
            }
            if (!seen.add(level)) {
                throw new InvalidSaveFileException("duplicate level record at " + where + ": " + level);
            }
            out.recordClear(level, stars, time, crystals);
        }
        return out;
    }

    /** 读取进度；文件不存在返回空进度，其余异常向上传播。 */
    public CoopProgress load() throws IOException, InvalidSaveFileException {
        if (!Files.exists(file)) {
            return new CoopProgress();
        }
        return parse(Files.readString(file, StandardCharsets.UTF_8));
    }

    /** 游戏策略：坏档隔离并通知，然后从空进度开始。 */
    public CoopProgress loadOrFresh() {
        try {
            return load();
        } catch (InvalidSaveFileException e) {
            quarantine();
            notifier.accept("双人闯关进度存档损坏，已重新开始记录（旧文件已隔离为 .corrupt）");
            return new CoopProgress();
        } catch (IOException e) {
            LOG.log(Level.WARNING, "could not read coop progress file " + file, e);
            return new CoopProgress();
        }
    }

    /**
     * 保存进度：同目录临时文件 + 原子替换；失败保留旧档并通知。
     *
     * @return true 表示写入成功
     */
    public boolean save(CoopProgress progress) {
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
            LOG.log(Level.WARNING, "could not save coop progress to " + file, e);
            try {
                Files.deleteIfExists(tmp);
            } catch (IOException ignored) {
                // 清临时文件失败不覆盖原始失败原因
            }
            notifier.accept("双人闯关进度写入失败，旧存档已保留");
            return false;
        }
    }

    /** 把坏档改名隔离，避免下次启动再次读到它。 */
    private void quarantine() {
        try {
            Files.move(file, corruptFile(), StandardCopyOption.REPLACE_EXISTING);
        } catch (IOException e) {
            LOG.log(Level.WARNING, "could not quarantine broken coop progress file " + file, e);
        }
    }
}
