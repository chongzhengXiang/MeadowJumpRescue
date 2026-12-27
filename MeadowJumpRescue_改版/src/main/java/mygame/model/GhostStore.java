package mygame.model;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.Base64;
import java.util.List;
import java.util.function.Consumer;
import java.util.logging.Level;
import java.util.logging.Logger;

/**
 * 幽灵轨迹存档：与其它存档同一套约定（{@code DEEPREEF 1} 魔数、坏档隔离为 {@code .corrupt}、不弹窗）。
 *
 * <p>文本格式（4 行，便于人眼确认文件类型）：</p>
 * <pre>
 * DEEPREEF 1
 * GHOST 1
 * frames=1800
 * &lt;Base64 载荷&gt;
 * </pre>
 *
 * <p>载荷为每帧 3 字节的紧凑位打包：x 占 10 位、y 占 10 位、姿态 2 位、朝向 1 位（共 23 位）。
 * 一局 30 秒的限时模式约 5.4KB 原始数据 / 7.2KB Base64，一局 5 分钟的无限模式约 54KB。</p>
 *
 * <p>三层结构沿用 {@link HighScoreStore}：{@link #parse(String)} 纯解析；{@link #load()} 传播异常；
 * {@link #loadOrEmpty()} 是游戏策略——坏档改名隔离后当作「没有幽灵」，通过注入的 {@code notifier} 告知视图。</p>
 */
public class GhostStore {

    /** 存档魔数（与其它存档一致）。 */
    public static final String MAGIC = "DEEPREEF 1";
    /** 文件类型 + 版本：第一行魔数之后的一行，用来区分「幽灵轨迹」与其它同为 DEEPREEF 1 的存档。 */
    public static final String KIND = "GHOST 1";
    /** 每帧打包后的字节数：10 + 10 + 2 + 1 = 23 位 → 3 字节。 */
    public static final int BYTES_PER_FRAME = 3;

    private static final Logger LOG = Logger.getLogger("mygame.model.GhostStore");

    private final Path file;
    private Consumer<String> notifier = message -> LOG.warning(message);

    public GhostStore(Path file) {
        if (file == null) {
            throw new IllegalArgumentException("ghost file path must not be null");
        }
        this.file = file;
    }

    /** 注入「如何告知玩家」，模型不直接操作界面。 */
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

    // ===================== 纯编码 / 解析 =====================

    /** 把轨迹编成存档文本；空轨迹不允许编码（调用方应先判断）。 */
    public static String format(GhostTrace trace) throws InvalidSaveFileException {
        if (trace == null) {
            throw new InvalidSaveFileException("ghost trace is null");
        }
        int frames = trace.frames();
        if (frames <= 0) {
            throw new InvalidSaveFileException("ghost trace is empty");
        }
        byte[] bytes = new byte[frames * BYTES_PER_FRAME];
        List<GhostTrace.Sample> samples = trace.samples();
        for (int i = 0; i < frames; i++) {
            GhostTrace.Sample s = samples.get(i);
            int v = (s.x() & 0x3FF)
                    | ((s.y() & 0x3FF) << 10)
                    | ((s.pose() & 0x3) << 20)
                    | ((s.facingLeft() ? 1 : 0) << 22);
            int off = i * BYTES_PER_FRAME;
            bytes[off] = (byte) (v & 0xFF);
            bytes[off + 1] = (byte) ((v >> 8) & 0xFF);
            bytes[off + 2] = (byte) ((v >> 16) & 0xFF);
        }
        return MAGIC + "\n" + KIND + "\nframes=" + frames + "\n"
                + Base64.getEncoder().encodeToString(bytes) + "\n";
    }

    /**
     * 纯解析：逐项校验魔数、类型、帧数、载荷长度与每个采样的取值范围。
     *
     * @throws InvalidSaveFileException 任意一项不合法
     */
    public static GhostTrace parse(String text) throws InvalidSaveFileException {
        if (text == null) {
            throw new InvalidSaveFileException("ghost text is null");
        }
        List<String> lines = text.lines().map(String::trim).filter(line -> !line.isEmpty()).toList();
        if (lines.isEmpty()) {
            throw new InvalidSaveFileException("ghost file is empty");
        }
        if (!MAGIC.equals(lines.get(0))) {
            throw new InvalidSaveFileException("bad magic header: " + lines.get(0));
        }
        if (lines.size() != 4) {
            throw new InvalidSaveFileException("expected exactly 4 lines, found " + lines.size());
        }
        if (!KIND.equals(lines.get(1))) {
            throw new InvalidSaveFileException("unsupported ghost kind: " + lines.get(1));
        }
        String countLine = lines.get(2);
        if (!countLine.startsWith("frames=")) {
            throw new InvalidSaveFileException("missing frames header: " + countLine);
        }
        final int frames;
        try {
            frames = Integer.parseInt(countLine.substring("frames=".length()));
        } catch (NumberFormatException e) {
            throw new InvalidSaveFileException("frame count is not a number: " + countLine, e);
        }
        if (frames <= 0) {
            throw new InvalidSaveFileException("frame count must be positive: " + frames);
        }
        final byte[] bytes;
        try {
            bytes = Base64.getDecoder().decode(lines.get(3));
        } catch (IllegalArgumentException e) {
            throw new InvalidSaveFileException("ghost payload is not valid base64", e);
        }
        if (bytes.length != frames * BYTES_PER_FRAME) {
            throw new InvalidSaveFileException("ghost payload length mismatch: expected "
                    + (frames * BYTES_PER_FRAME) + ", found " + bytes.length);
        }
        List<GhostTrace.Sample> samples = new ArrayList<>(frames);
        for (int i = 0; i < frames; i++) {
            int off = i * BYTES_PER_FRAME;
            int v = (bytes[off] & 0xFF) | ((bytes[off + 1] & 0xFF) << 8) | ((bytes[off + 2] & 0xFF) << 16);
            int x = v & 0x3FF;
            int y = (v >> 10) & 0x3FF;
            int pose = (v >> 20) & 0x3;
            boolean facingLeft = ((v >> 22) & 1) != 0;
            if (x > GameConfig.WORLD_WIDTH || y > GameConfig.WORLD_HEIGHT) {
                throw new InvalidSaveFileException("ghost sample out of world bounds at frame " + i
                        + ": (" + x + "," + y + ")");
            }
            samples.add(new GhostTrace.Sample(x, y, pose, facingLeft));
        }
        return GhostTrace.of(samples);
    }

    // ===================== 文件读写 =====================

    /** 读取存档；文件不存在返回空轨迹，其余异常向上传播。 */
    public GhostTrace load() throws IOException, InvalidSaveFileException {
        if (!Files.exists(file)) {
            return GhostTrace.empty();
        }
        return parse(Files.readString(file, StandardCharsets.UTF_8));
    }

    /** 游戏策略：坏档隔离为 .corrupt 并通知，然后当作「没有幽灵」。 */
    public GhostTrace loadOrEmpty() {
        try {
            return load();
        } catch (InvalidSaveFileException e) {
            quarantine();
            notifier.accept("Your saved ghost could not be read (" + e.getMessage() + "). Starting without a ghost.");
            return GhostTrace.empty();
        } catch (IOException e) {
            LOG.log(Level.WARNING, "could not read ghost file " + file, e);
            return GhostTrace.empty();
        }
    }

    /** 保存轨迹：空轨迹不写文件；吞掉 IO / 编码异常只记日志，不影响游戏继续运行。 */
    public void saveQuietly(GhostTrace trace) {
        if (trace == null || trace.isEmpty()) {
            return;
        }
        try {
            String text = format(trace);
            Path parent = file.toAbsolutePath().getParent();
            if (parent != null) {
                Files.createDirectories(parent);
            }
            Files.writeString(file, text, StandardCharsets.UTF_8);
        } catch (IOException | InvalidSaveFileException e) {
            LOG.log(Level.WARNING, "could not save ghost to " + file, e);
        }
    }

    /** 把坏档改名隔离，避免下次启动再次读到它。 */
    private void quarantine() {
        try {
            Files.move(file, corruptFile(), StandardCopyOption.REPLACE_EXISTING);
        } catch (IOException e) {
            LOG.log(Level.WARNING, "could not quarantine broken ghost file " + file, e);
        }
    }
}
