package mygame.model;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.BitSet;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.function.Consumer;
import java.util.logging.Level;
import java.util.logging.Logger;

/**
 * 探索闯关进度存档 {@code explore-progress.txt}：与其它存档同风格（魔数 + 纯文本 + 坏档隔离 + 原子写入）。
 *
 * <pre>
 * DEEPREEF 1
 * level 1 stars 2 time 16.9 coins 10 pearls 2
 * fog 1 cols 10 rows 4 bits 1111100000111110000011111000001111100000
 * </pre>
 *
 * <p>记录行分两类，按关号升序、同关先 level 后 fog：</p>
 * <ul>
 *   <li>{@code level <关号> stars <0~3> time <秒> coins <枚> pearls <颗>}：通关评价记录（10 字段），
 *       字段顺序与双人 {@code coop-progress.txt} 对齐；星数 &gt; 0 才写（星数 0 的行读取时忽略）；</li>
 *   <li>{@code fog <关号> cols <列> rows <行> bits <0/1串>}：小地图迷雾的已探索位图（8 字段），
 *       位串按行优先逐格 '0'/'1'，长度必须等于 cols×rows；没有任何已探索格时不写。</li>
 * </ul>
 * <p><b>旧档兼容（C1 之前）</b>：8 字段的 {@code level <关号> cleared <0/1> time <秒> coins <枚>} 仍可读 ——
 * cleared 为 1 时按当前关卡用 {@link ExploreProgress#computeStars} 推导 1~2★（旧档未记晶石，记 0），
 * cleared 为 0 的行忽略；下次保存自动改写为新格式。其余任何一行结构不合法都按坏档处理：
 * 改名为 {@code .corrupt} 并通过 notifier 提示，然后从空进度开始。
 * 唯一的宽容规则：fog 行的 cols/rows 与世界当前格网不一致（例如后续关卡改宽）时忽略该行，不判坏档。</p>
 */
public class ExploreProgressStore {

    /** 默认存档文件名。 */
    public static final String DEFAULT_FILE = "explore-progress.txt";
    /** 存档魔数（版本号）。 */
    public static final String MAGIC = "DEEPREEF 1";

    private static final Logger LOG = Logger.getLogger("mygame.model.ExploreProgressStore");

    private final Path file;
    private Consumer<String> notifier = message -> LOG.warning(message);

    public ExploreProgressStore() {
        this(DEFAULT_FILE);
    }

    public ExploreProgressStore(String path) {
        this(Path.of(path));
    }

    public ExploreProgressStore(Path file) {
        if (file == null) {
            throw new IllegalArgumentException("explore progress file path must not be null");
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

    /** 把进度格式化为多行文本（只写已通关关卡与有探索记录的关卡）。 */
    public static String format(ExploreProgress p) {
        StringBuilder sb = new StringBuilder();
        sb.append(MAGIC).append('\n');
        for (int n = 1; n <= ExploreCatalog.LEVEL_COUNT; n++) {
            if (p.starsOf(n) > 0) {
                sb.append("level ").append(n)
                        .append(" stars ").append(p.starsOf(n))
                        .append(" time ").append(String.format(Locale.ROOT, "%.1f", p.bestTimeOf(n)))
                        .append(" coins ").append(p.bestCoinsOf(n))
                        .append(" pearls ").append(p.bestPearlsOf(n))
                        .append('\n');
            }
            if (p.exploredCount(n) > 0) {
                int worldWidth = ExploreCatalog.level(n).worldWidth();
                sb.append("fog ").append(n)
                        .append(" cols ").append(ExploreFog.cols(worldWidth))
                        .append(" rows ").append(ExploreFog.rows())
                        .append(" bits ").append(ExploreFog.toBitString(p.exploredOf(n), worldWidth))
                        .append('\n');
            }
        }
        return sb.toString();
    }

    /**
     * 纯解析：校验魔数、字段顺序、取值范围与重复关号。
     *
     * @throws InvalidSaveFileException 任意一处不合法
     */
    public static ExploreProgress parse(String text) throws InvalidSaveFileException {
        if (text == null) {
            throw new InvalidSaveFileException("explore progress text is null");
        }
        List<String> lines = text.lines().map(String::trim).filter(line -> !line.isEmpty()).toList();
        if (lines.isEmpty()) {
            throw new InvalidSaveFileException("explore progress file is empty");
        }
        if (!MAGIC.equals(lines.get(0))) {
            throw new InvalidSaveFileException("bad magic header: " + lines.get(0));
        }
        ExploreProgress out = new ExploreProgress();
        Set<Integer> seenLevels = new HashSet<>();
        Set<Integer> seenFog = new HashSet<>();
        for (int i = 1; i < lines.size(); i++) {
            String[] t = lines.get(i).split("\\s+");
            String where = "line " + (i + 1);
            String type = t[0];
            if ("fog".equals(type)) {
                parseFog(t, where, out, seenFog);
            } else if ("level".equals(type)) {
                parseLevel(t, where, out, seenLevels);
            } else {
                throw new InvalidSaveFileException("unknown record type at " + where + ": " + lines.get(i));
            }
        }
        return out;
    }

    /** 解析一行 level 通关记录：兼容新 10 字段格式与旧 8 字段格式。 */
    private static void parseLevel(String[] t, String where, ExploreProgress out, Set<Integer> seenLevels)
            throws InvalidSaveFileException {
        if (t.length == 10 && "level".equals(t[0]) && "stars".equals(t[2])
                && "time".equals(t[4]) && "coins".equals(t[6]) && "pearls".equals(t[8])) {
            parseLevelV2(t, where, out, seenLevels);
        } else if (t.length == 8 && "level".equals(t[0]) && "cleared".equals(t[2])
                && "time".equals(t[4]) && "coins".equals(t[6])) {
            parseLevelLegacy(t, where, out, seenLevels);
        } else {
            throw new InvalidSaveFileException("bad record format at " + where);
        }
    }

    /** 新格式：{@code level N stars S time T coins C pearls P}；{@code stars} 0 的行接受但忽略。 */
    private static void parseLevelV2(String[] t, String where, ExploreProgress out, Set<Integer> seenLevels)
            throws InvalidSaveFileException {
        int level;
        int stars;
        double time;
        int coins;
        int pearls;
        try {
            level = Integer.parseInt(t[1]);
            stars = Integer.parseInt(t[3]);
            time = Double.parseDouble(t[5]);
            coins = Integer.parseInt(t[7]);
            pearls = Integer.parseInt(t[9]);
        } catch (NumberFormatException e) {
            throw new InvalidSaveFileException("non-numeric field at " + where, e);
        }
        if (level < 1 || level > ExploreCatalog.LEVEL_COUNT) {
            throw new InvalidSaveFileException("level out of range at " + where + ": " + level);
        }
        if (stars < 0 || stars > ExploreCatalog.STARS_PER_LEVEL) {
            throw new InvalidSaveFileException("stars out of range at " + where + ": " + stars);
        }
        if (!Double.isFinite(time) || time < 0) {
            throw new InvalidSaveFileException("invalid time at " + where + ": " + time);
        }
        if (coins < 0) {
            throw new InvalidSaveFileException("coins out of range at " + where + ": " + coins);
        }
        if (pearls < 0) {
            throw new InvalidSaveFileException("pearls out of range at " + where + ": " + pearls);
        }
        if (!seenLevels.add(level)) {
            throw new InvalidSaveFileException("duplicate level record at " + where + ": " + level);
        }
        if (stars > 0) {
            out.recordClear(level, stars, time, coins, pearls);
        }
    }

    /**
     * 旧格式（C1 之前）：{@code level N cleared F time T coins C}。
     * cleared 为 1 时按用时推导 1~2★（旧档未记录晶石，记 0）；cleared 为 0 的行忽略。
     */
    private static void parseLevelLegacy(String[] t, String where, ExploreProgress out, Set<Integer> seenLevels)
            throws InvalidSaveFileException {
        int level;
        int clearedFlag;
        double time;
        int coins;
        try {
            level = Integer.parseInt(t[1]);
            clearedFlag = Integer.parseInt(t[3]);
            time = Double.parseDouble(t[5]);
            coins = Integer.parseInt(t[7]);
        } catch (NumberFormatException e) {
            throw new InvalidSaveFileException("non-numeric field at " + where, e);
        }
        if (level < 1 || level > ExploreCatalog.LEVEL_COUNT) {
            throw new InvalidSaveFileException("level out of range at " + where + ": " + level);
        }
        if (clearedFlag != 0 && clearedFlag != 1) {
            throw new InvalidSaveFileException("cleared flag out of range at " + where + ": " + clearedFlag);
        }
        if (!Double.isFinite(time) || time < 0) {
            throw new InvalidSaveFileException("invalid time at " + where + ": " + time);
        }
        if (coins < 0) {
            throw new InvalidSaveFileException("coins out of range at " + where + ": " + coins);
        }
        if (!seenLevels.add(level)) {
            throw new InvalidSaveFileException("duplicate level record at " + where + ": " + level);
        }
        if (clearedFlag == 1) {
            int stars = ExploreProgress.computeStars(ExploreCatalog.level(level), time, 0);
            out.recordClear(level, stars, time, coins, 0);
        }
    }

    /**
     * 解析一行 fog 探索位图记录。结构错误一律判坏档；只有 cols/rows 与当前关卡格网不一致时
     * 忽略该行（源仍校验位串长度与字符，防止坏数据静默通过）。
     */
    private static void parseFog(String[] t, String where, ExploreProgress out, Set<Integer> seenFog)
            throws InvalidSaveFileException {
        if (t.length != 8 || !"cols".equals(t[2]) || !"rows".equals(t[4]) || !"bits".equals(t[6])) {
            throw new InvalidSaveFileException("bad fog record format at " + where);
        }
        int level;
        int cols;
        int rows;
        try {
            level = Integer.parseInt(t[1]);
            cols = Integer.parseInt(t[3]);
            rows = Integer.parseInt(t[5]);
        } catch (NumberFormatException e) {
            throw new InvalidSaveFileException("non-numeric fog field at " + where, e);
        }
        if (level < 1 || level > ExploreCatalog.LEVEL_COUNT) {
            throw new InvalidSaveFileException("fog level out of range at " + where + ": " + level);
        }
        if (cols <= 0 || rows <= 0 || cols > 1024 || rows > 1024) {
            throw new InvalidSaveFileException("fog grid out of range at " + where + ": " + cols + "x" + rows);
        }
        if (!seenFog.add(level)) {
            throw new InvalidSaveFileException("duplicate fog record at " + where + ": " + level);
        }
        BitSet parsed;
        try {
            parsed = ExploreFog.fromBitString(t[7], cols, rows);
        } catch (IllegalArgumentException e) {
            throw new InvalidSaveFileException("invalid fog bits at " + where, e);
        }
        int worldWidth = ExploreCatalog.level(level).worldWidth();
        if (cols == ExploreFog.cols(worldWidth) && rows == ExploreFog.rows()) {
            out.mergeExplored(level, parsed);
        }
        // 网格尺寸与当前关卡不一致：忽略该行（关卡后续改宽/改高时旧迷雾作废，但存档其余内容保留）
    }

    /** 读取进度；文件不存在返回空进度，其余异常向上传播。 */
    public ExploreProgress load() throws IOException, InvalidSaveFileException {
        if (!Files.exists(file)) {
            return new ExploreProgress();
        }
        return parse(Files.readString(file, StandardCharsets.UTF_8));
    }

    /** 游戏策略：坏档隔离并通知，然后从空进度开始。 */
    public ExploreProgress loadOrFresh() {
        try {
            return load();
        } catch (InvalidSaveFileException e) {
            quarantine();
            notifier.accept("探索闯关进度存档损坏，已重新开始记录（旧文件已隔离为 .corrupt）");
            return new ExploreProgress();
        } catch (IOException e) {
            LOG.log(Level.WARNING, "could not read explore progress file " + file, e);
            return new ExploreProgress();
        }
    }

    /**
     * 保存进度：同目录临时文件 + 原子替换；失败保留旧档并通知。
     *
     * @return true 表示写入成功
     */
    public boolean save(ExploreProgress progress) {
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
            LOG.log(Level.WARNING, "could not save explore progress to " + file, e);
            try {
                Files.deleteIfExists(tmp);
            } catch (IOException ignored) {
                // 清临时文件失败不覆盖原始失败原因
            }
            notifier.accept("探索闯关进度写入失败，旧存档已保留");
            return false;
        }
    }

    /** 把坏档改名隔离，避免下次启动再次读到它。 */
    private void quarantine() {
        try {
            Files.move(file, corruptFile(), StandardCopyOption.REPLACE_EXISTING);
        } catch (IOException e) {
            LOG.log(Level.WARNING, "could not quarantine broken explore progress file " + file, e);
        }
    }
}
