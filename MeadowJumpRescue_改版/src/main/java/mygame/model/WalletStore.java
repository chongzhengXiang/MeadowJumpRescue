package mygame.model;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.List;
import java.util.function.Consumer;
import java.util.logging.Level;
import java.util.logging.Logger;

/**
 * 金币账本存档 {@code coins.txt}：与 {@link HighScoreStore} 同风格的两行纯文本。
 *
 * <pre>
 * DEEPREEF 1
 * 1280
 * </pre>
 *
 * <p>三层结构：{@link #parse(String)} 纯解析；{@link #load()} 传播异常；
 * {@link #loadOrFresh()} 遇到坏档改名为 {@code .corrupt} 隔离并通过 notifier 通知玩家，
 * 然后从 0 开始；{@link #save(int)} 先写临时文件再原子替换，失败保留旧档并通知。</p>
 */
public class WalletStore {

    /** 默认存档文件名。 */
    public static final String DEFAULT_FILE = "coins.txt";
    /** 存档魔数（版本号）。 */
    public static final String MAGIC = "DEEPREEF 1";

    private static final Logger LOG = Logger.getLogger("mygame.model.WalletStore");

    private final Path file;
    private Consumer<String> notifier = message -> LOG.warning(message);

    public WalletStore() {
        this(DEFAULT_FILE);
    }

    public WalletStore(String path) {
        this(Path.of(path));
    }

    public WalletStore(Path file) {
        if (file == null) {
            throw new IllegalArgumentException("wallet file path must not be null");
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

    /**
     * 纯解析：校验魔数、行数与余额范围（非负整数）。
     *
     * @throws InvalidSaveFileException 任意一项不合法
     */
    public static int parse(String text) throws InvalidSaveFileException {
        if (text == null) {
            throw new InvalidSaveFileException("wallet text is null");
        }
        List<String> lines = text.lines().map(String::trim).filter(line -> !line.isEmpty()).toList();
        if (lines.isEmpty()) {
            throw new InvalidSaveFileException("wallet file is empty");
        }
        if (!MAGIC.equals(lines.get(0))) {
            throw new InvalidSaveFileException("bad magic header: " + lines.get(0));
        }
        if (lines.size() != 2) {
            throw new InvalidSaveFileException("expected exactly 2 lines, found " + lines.size());
        }
        final int value;
        try {
            value = Integer.parseInt(lines.get(1));
        } catch (NumberFormatException e) {
            throw new InvalidSaveFileException("balance is not a number: " + lines.get(1), e);
        }
        if (value < 0) {
            throw new InvalidSaveFileException("balance must not be negative: " + value);
        }
        return value;
    }

    /** 读取余额；文件不存在返回 0，其余异常向上传播。 */
    public int load() throws IOException, InvalidSaveFileException {
        if (!Files.exists(file)) {
            return 0;
        }
        return parse(Files.readString(file, StandardCharsets.UTF_8));
    }

    /** 游戏策略：坏档隔离并通知，然后从 0 开始。 */
    public int loadOrFresh() {
        try {
            return load();
        } catch (InvalidSaveFileException e) {
            quarantine();
            notifier.accept("金币存档损坏，已从 0 重新开始（旧文件已隔离为 .corrupt）");
            return 0;
        } catch (IOException e) {
            LOG.log(Level.WARNING, "could not read wallet file " + file, e);
            return 0;
        }
    }

    /**
     * 保存余额：同目录临时文件 + 原子替换；失败保留旧档并通知。
     *
     * @return true 表示写入成功
     */
    public boolean save(int balance) {
        int safe = Math.max(0, balance);
        Path tmp = file.resolveSibling(file.getFileName() + ".tmp");
        try {
            Path parent = file.toAbsolutePath().getParent();
            if (parent != null) {
                Files.createDirectories(parent);
            }
            Files.writeString(tmp, MAGIC + System.lineSeparator() + safe + System.lineSeparator(),
                    StandardCharsets.UTF_8);
            try {
                Files.move(tmp, file, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);
            } catch (AtomicMoveNotSupportedException e) {
                Files.move(tmp, file, StandardCopyOption.REPLACE_EXISTING);
            }
            return true;
        } catch (IOException e) {
            LOG.log(Level.WARNING, "could not save wallet to " + file, e);
            try {
                Files.deleteIfExists(tmp);
            } catch (IOException ignored) {
                // 清临时文件失败不覆盖原始失败原因
            }
            notifier.accept("金币存档写入失败，旧存档已保留");
            return false;
        }
    }

    /** 把坏档改名隔离，避免下次启动再次读到它。 */
    private void quarantine() {
        try {
            Files.move(file, corruptFile(), StandardCopyOption.REPLACE_EXISTING);
        } catch (IOException e) {
            LOG.log(Level.WARNING, "could not quarantine broken wallet file " + file, e);
        }
    }
}
