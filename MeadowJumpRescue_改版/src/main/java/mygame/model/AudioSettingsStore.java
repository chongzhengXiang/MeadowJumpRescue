package mygame.model;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.function.Consumer;
import java.util.logging.Level;
import java.util.logging.Logger;

/**
 * 音乐设置存档 {@code audio-settings.txt}：坏档隔离 + 原子写入，口径与其它 Store 一致。
 */
public class AudioSettingsStore {

    /** 默认存档文件名。 */
    public static final String DEFAULT_FILE = "audio-settings.txt";

    private static final Logger LOG = Logger.getLogger("mygame.model.AudioSettingsStore");

    private final Path file;
    private Consumer<String> notifier = message -> LOG.warning(message);

    public AudioSettingsStore() {
        this(DEFAULT_FILE);
    }

    public AudioSettingsStore(String path) {
        this(Path.of(path));
    }

    public AudioSettingsStore(Path file) {
        if (file == null) {
            throw new IllegalArgumentException("audio settings file path must not be null");
        }
        this.file = file;
    }

    public void setNotifier(Consumer<String> n) {
        this.notifier = n == null ? message -> { } : n;
    }

    public Path file() {
        return file;
    }

    public Path corruptFile() {
        return file.resolveSibling(file.getFileName() + ".corrupt");
    }

    /** 读取设置；文件不存在返回默认设置。 */
    public AudioSettings load() throws IOException, InvalidSaveFileException {
        if (!Files.exists(file)) {
            return AudioSettings.defaults();
        }
        return AudioSettings.parse(Files.readString(file, StandardCharsets.UTF_8));
    }

    /** 游戏策略：坏档隔离为 .corrupt 并通知，然后使用默认设置。 */
    public AudioSettings loadOrFresh() {
        try {
            return load();
        } catch (InvalidSaveFileException e) {
            quarantine();
            notifier.accept("音乐设置存档损坏，已恢复默认设置（旧文件已隔离为 .corrupt）");
            return AudioSettings.defaults();
        } catch (IOException e) {
            LOG.log(Level.WARNING, "could not read audio settings file " + file, e);
            return AudioSettings.defaults();
        }
    }

    /** 保存设置：同目录临时文件 + 原子替换；失败保留旧档并通知。 */
    public boolean save(AudioSettings settings) {
        if (settings == null) {
            return false;
        }
        Path tmp = file.resolveSibling(file.getFileName() + ".tmp");
        try {
            Path parent = file.toAbsolutePath().getParent();
            if (parent != null) {
                Files.createDirectories(parent);
            }
            Files.writeString(tmp, settings.format(), StandardCharsets.UTF_8);
            try {
                Files.move(tmp, file, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);
            } catch (AtomicMoveNotSupportedException e) {
                Files.move(tmp, file, StandardCopyOption.REPLACE_EXISTING);
            }
            return true;
        } catch (IOException e) {
            LOG.log(Level.WARNING, "could not save audio settings to " + file, e);
            try {
                Files.deleteIfExists(tmp);
            } catch (IOException ignored) {
                // 清临时文件失败不覆盖原始失败原因
            }
            return false;
        }
    }

    private void quarantine() {
        try {
            Files.move(file, corruptFile(), StandardCopyOption.REPLACE_EXISTING);
        } catch (IOException e) {
            LOG.log(Level.WARNING, "could not quarantine broken audio settings file " + file, e);
        }
    }
}
