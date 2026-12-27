package mygame.model;

import java.util.List;

/**
 * 音乐播放器设置（不可变值对象）：上次选中的歌曲文件名、循环模式、两路音量与静音开关。
 *
 * <p>文本格式与其它存档一致，使用 {@code DEEPREEF 1} 魔数开头：</p>
 * <pre>
 * DEEPREEF 1
 * track 许嵩 - 幻听.mp3
 * mode all
 * music 70
 * sfx 85
 * muted 0
 * </pre>
 *
 * <p>{@code track} 为空表示还没有选过歌（首次启动时播放歌单第一首）；
 * {@code mode} 取 {@code one / all / shuffle}；两路音量范围 0–100；{@code muted} 取 0/1。
 * 键可以缺省（取默认值），出现未知键或越界值时视为坏档。</p>
 */
public record AudioSettings(String trackFile, LoopMode loopMode, int musicVolume, int sfxVolume, boolean muted) {

    /** 存档魔数（版本号）。 */
    public static final String MAGIC = "DEEPREEF 1";

    /** 规范化：null → 默认值，音量夹到 0–100，歌曲名去首尾空白。 */
    public AudioSettings {
        trackFile = trackFile == null ? "" : trackFile.trim();
        loopMode = loopMode == null ? LoopMode.ALL : loopMode;
        musicVolume = Math.max(0, Math.min(100, musicVolume));
        sfxVolume = Math.max(0, Math.min(100, sfxVolume));
    }

    /** 默认设置：未选歌、列表循环、音乐 70、音效 85、不静音。 */
    public static AudioSettings defaults() {
        return new AudioSettings("", LoopMode.ALL, 70, 85, false);
    }

    /** 序列化为多行文本。 */
    public String format() {
        return MAGIC + "\n"
                + "track " + trackFile + "\n"
                + "mode " + loopMode.id() + "\n"
                + "music " + musicVolume + "\n"
                + "sfx " + sfxVolume + "\n"
                + "muted " + (muted ? 1 : 0) + "\n";
    }

    /**
     * 纯解析：校验魔数与每个键的取值。
     *
     * @throws InvalidSaveFileException 文本为 null、缺魔数或任一键非法
     */
    public static AudioSettings parse(String text) throws InvalidSaveFileException {
        if (text == null) {
            throw new InvalidSaveFileException("audio settings text is null");
        }
        List<String> lines = text.lines().map(String::trim).filter(line -> !line.isEmpty()).toList();
        if (lines.isEmpty()) {
            throw new InvalidSaveFileException("audio settings file is empty");
        }
        if (!MAGIC.equals(lines.get(0))) {
            throw new InvalidSaveFileException("bad magic header: " + lines.get(0));
        }
        AudioSettings d = defaults();
        String track = d.trackFile();
        LoopMode mode = d.loopMode();
        int music = d.musicVolume();
        int sfx = d.sfxVolume();
        boolean muted = d.muted();
        for (int i = 1; i < lines.size(); i++) {
            String line = lines.get(i);
            int sp = line.indexOf(' ');
            String key = sp < 0 ? line : line.substring(0, sp);
            String value = sp < 0 ? "" : line.substring(sp + 1).trim();
            switch (key) {
                case "track" -> track = value;
                case "mode" -> {
                    LoopMode m = LoopMode.fromId(value);
                    if (m == null) {
                        throw new InvalidSaveFileException("bad loop mode: " + value);
                    }
                    mode = m;
                }
                case "music" -> music = parseVolume("music", value);
                case "sfx" -> sfx = parseVolume("sfx", value);
                case "muted" -> {
                    if ("1".equals(value) || "true".equalsIgnoreCase(value)) {
                        muted = true;
                    } else if ("0".equals(value) || "false".equalsIgnoreCase(value)) {
                        muted = false;
                    } else {
                        throw new InvalidSaveFileException("bad muted value: " + value);
                    }
                }
                default -> throw new InvalidSaveFileException("unknown key: " + key);
            }
        }
        return new AudioSettings(track, mode, music, sfx, muted);
    }

    private static int parseVolume(String key, String value) throws InvalidSaveFileException {
        final int v;
        try {
            v = Integer.parseInt(value);
        } catch (NumberFormatException e) {
            throw new InvalidSaveFileException(key + " volume is not a number: " + value, e);
        }
        if (v < 0 || v > 100) {
            throw new InvalidSaveFileException(key + " volume out of range 0-100: " + v);
        }
        return v;
    }
}
