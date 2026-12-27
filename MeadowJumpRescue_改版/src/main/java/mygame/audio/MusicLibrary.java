package mygame.audio;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.stream.Stream;

/**
 * 音乐库扫描：读取 {@code audio/music/} 下的 .mp3 / .wav 文件，按文件名排序，文件名去掉扩展名作为显示名。
 * 以后加歌只需要把文件放进目录并重启游戏，不改代码。
 */
public final class MusicLibrary {

    /** 相对于游戏工作目录的歌单目录。 */
    public static final String DIR = "audio/music";

    private MusicLibrary() {
        throw new AssertionError("MusicLibrary is a utility class");
    }

    /** 扫描目录；目录不存在或不可读时返回空列表。 */
    public static List<MusicTrack> scan(Path dir) {
        if (dir == null || !Files.isDirectory(dir)) {
            return List.of();
        }
        List<MusicTrack> out = new ArrayList<>();
        try (Stream<Path> s = Files.list(dir)) {
            s.filter(Files::isRegularFile)
                    .filter(MusicLibrary::isSupported)
                    .sorted(Comparator.comparing(p -> p.getFileName().toString()))
                    .forEach(p -> out.add(new MusicTrack(p, titleOf(p))));
        } catch (IOException | RuntimeException e) {
            return List.of();
        }
        return List.copyOf(out);
    }

    /** 是否支持该扩展名（.mp3 / .wav，大小写不敏感）。 */
    public static boolean isSupported(Path path) {
        if (path == null || path.getFileName() == null) {
            return false;
        }
        String name = path.getFileName().toString().toLowerCase(Locale.ROOT);
        return name.endsWith(".mp3") || name.endsWith(".wav");
    }

    /** 显示名：去掉扩展名。 */
    public static String titleOf(Path path) {
        String name = path.getFileName().toString();
        int dot = name.lastIndexOf('.');
        return dot > 0 ? name.substring(0, dot) : name;
    }
}
