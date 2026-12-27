package mygame.audio;

import java.nio.file.Path;

/**
 * 歌单里的一首歌。
 *
 * @param path  音频文件路径（.mp3 或 .wav）
 * @param title 显示名：文件名去掉扩展名
 */
public record MusicTrack(Path path, String title) {

    /** 文件名（含扩展名），设置存档里用它来记住选中的歌。 */
    public String fileName() {
        return path.getFileName().toString();
    }
}
