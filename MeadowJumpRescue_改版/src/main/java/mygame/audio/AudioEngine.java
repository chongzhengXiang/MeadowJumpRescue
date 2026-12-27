package mygame.audio;

import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.EnumMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Random;
import java.util.concurrent.ConcurrentLinkedQueue;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;
import javax.sound.sampled.AudioFormat;
import javax.sound.sampled.AudioSystem;
import javax.sound.sampled.SourceDataLine;
import mygame.model.LoopMode;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * 游戏音频引擎：一个后台守护线程同时负责「流式解码 BGM + 一次性音效混音 + 写声卡」。
 *
 * <ul>
 *   <li><b>音效</b>：{@link SoundId} 对应的 WAV 在 {@link #init} 时一次性读进内存（约 0.7MB），
 *       {@link #play(SoundId)} 只是把短 PCM 放进无锁队列，由混音线程叠加到当前输出块；</li>
 *   <li><b>音乐</b>：{@link #init} 传入歌单路径（{@link MusicLibrary} 扫描得到），MP3 用 JLayer 逐帧解码、
 *       WAV 用顺序读取，均流式输出 44.1kHz 立体声；支持单曲循环 / 列表循环 / 随机播放；</li>
 *   <li><b>切换</b>：切歌先淡出约 0.1 秒再开新曲淡入，暂停 / 静音只是停止解码并淡出，恢复后从原位置继续；</li>
 *   <li><b>低延迟</b>：小输出块（256 帧 ≈ 5.8ms）+ 小缓冲（5 块 ≈ 29ms），按键音效几乎即时出声；</li>
 *   <li><b>容错</b>：坏文件、无声卡、设备占用都只记一条警告并静默跳过，绝不让游戏崩或卡住 EDT。</li>
 * </ul>
 *
 * <p>线程约定：公开方法可从任意线程调用（实际都在 EDT），耗时操作全部在音频线程完成。</p>
 */
public final class AudioEngine {

    /** 输出采样率（Hz）。 */
    public static final int SAMPLE_RATE = 44100;
    private static final int CHANNELS = 2;
    /**
     * 每个输出块的帧数：256 帧 ≈ 5.8ms。
     * 块越小，从“请求播放音效”到“声音写进声卡”的等待越短（同步性越好）；
     * 256 帧对 MP3 解码（每块不到 0.1ms）和混音来说绰绰有余。
     */
    private static final int BLOCK_FRAMES = 256;
    /**
     * 声卡输出缓冲保留的块数：5 块 ≈ 29ms。
     * 缓冲越大越不容易断音，但已经写进缓冲的旧声音必须先播完，新音效就得排队等——
     * 之前保留 8 个 1024 帧的块（约 186ms），按键音效会明显“慢半拍”；现在压到 29ms 以内。
     */
    private static final int OUT_BUFFER_BLOCKS = 5;
    /** 每个输出块（约 5.8ms）的音量渐变步长：约 17 个块（约 100ms）完成一次淡入 / 淡出。 */
    private static final float FADE_STEP = 0.06f;
    /** 音乐总线增益：给音效留出动态余量。 */
    private static final float MUSIC_GAIN = 0.62f;
    private static final int MAX_ACTIVE_VOICES = 16;
    private static final int MAX_QUEUED_VOICES = 32;

    private static final Logger LOG = LoggerFactory.getLogger(AudioEngine.class);

    private static final Object INIT_LOCK = new Object();
    private static volatile boolean started;
    private static volatile boolean available;

    private static volatile List<Path> playlist = List.of();
    private static volatile LoopMode loopMode = LoopMode.ALL;
    private static volatile int currentIndex = -1;
    private static volatile boolean paused;
    private static volatile boolean muted;
    private static volatile int musicVolume = 70;
    private static volatile int sfxVolume = 85;

    private static final AtomicInteger PENDING_PLAY = new AtomicInteger(-1);
    private static final AtomicBoolean PENDING_TOGGLE_PAUSE = new AtomicBoolean(false);
    private static final ConcurrentLinkedQueue<Voice> PENDING_VOICES = new ConcurrentLinkedQueue<>();
    private static final Map<SoundId, short[]> SFX = new EnumMap<>(SoundId.class);
    private static final Random RANDOM = new Random();

    private AudioEngine() {
        throw new AssertionError("AudioEngine is a utility class");
    }

    /** 正在发声的一次性音效。 */
    private static final class Voice {
        final short[] data;
        final float volume;
        int pos;

        Voice(short[] data, float volume) {
            this.data = data;
            this.volume = volume;
        }
    }

    // ===================== 初始化 =====================

    /**
     * 初始化并启动音频线程（重复调用只更新歌单 / 设置，不会启动第二个线程）。
     * 不抛任何异常：没有可用声卡时所有接口退化为空操作，游戏照常运行。
     *
     * @param tracks       歌单路径（可为空列表）
     * @param mode         循环模式
     * @param musicVol     音乐音量 0–100
     * @param sfxVol       音效音量 0–100
     * @param mutedSetting 是否静音
     */
    public static void init(List<Path> tracks, LoopMode mode, int musicVol, int sfxVol, boolean mutedSetting) {
        synchronized (INIT_LOCK) {
            playlist = tracks == null ? List.of() : List.copyOf(tracks);
            if (mode != null) {
                loopMode = mode;
            }
            musicVolume = clampVolume(musicVol);
            sfxVolume = clampVolume(sfxVol);
            muted = mutedSetting;
            if (!started) {
                loadSfx();
                started = true;
                LOG.info("音频初始化：歌单 {} 首{}", playlist.size(),
                        playlist.isEmpty() ? "（未在 audio/music 找到 .mp3 / .wav）" : "，首曲 " + playlist.get(0).getFileName());
                Thread t = new Thread(AudioEngine::run, "audio-mixer");
                t.setDaemon(true);
                t.start();
            }
        }
    }

    /** 类路径里的音效一次性读进内存；缺失或损坏的单个音效只警告、跳过。 */
    private static void loadSfx() {
        SFX.clear();
        for (SoundId id : SoundId.values()) {
            try (InputStream in = AudioEngine.class.getResourceAsStream(id.resourcePath())) {
                if (in == null) {
                    LOG.warn("音效资源缺失: {}", id.resourcePath());
                    continue;
                }
                short[] pcm = WavCodec.decodeMono(in.readAllBytes());
                if (pcm.length > 0) {
                    SFX.put(id, pcm);
                }
            } catch (IOException | RuntimeException e) {
                LOG.warn("音效加载失败 {}: {}", id, e.toString());
            }
        }
    }

    // ===================== 音效 =====================

    /** 播放一次音效（静音或音效音量为 0 时直接丢弃）。 */
    public static void play(SoundId id) {
        if (!started || id == null || muted || sfxVolume <= 0) {
            return;
        }
        short[] data = SFX.get(id);
        if (data == null || data.length == 0) {
            return;
        }
        if (PENDING_VOICES.size() >= MAX_QUEUED_VOICES) {
            return;
        }
        PENDING_VOICES.add(new Voice(data, sfxVolume / 100f));
    }

    // ===================== 音乐控制 =====================

    /**
     * 播放歌单里第 {@code index} 首（从曲首开始）。
     * 实际切换由音频线程完成：约 0.1 秒淡出后开新曲，{@link #currentIndex()} 随之更新。
     */
    public static void playIndex(int index) {
        if (!started || index < 0 || index >= playlist.size()) {
            return;
        }
        PENDING_PLAY.set(index);
    }

    /** 暂停 / 继续（无曲目或未开始时忽略）。 */
    public static void togglePause() {
        if (started && currentIndex >= 0) {
            PENDING_TOGGLE_PAUSE.set(true);
        }
    }

    public static boolean isPaused() {
        return paused;
    }

    /** 当前实际加载的曲目下标；没有可播放曲目时为 -1。 */
    public static int currentIndex() {
        return currentIndex;
    }

    public static LoopMode loopMode() {
        return loopMode;
    }

    public static void setLoopMode(LoopMode mode) {
        if (mode != null) {
            loopMode = mode;
        }
    }

    /** 切换到下一种循环模式并返回新模式。 */
    public static LoopMode cycleLoopMode() {
        LoopMode next = loopMode.next();
        loopMode = next;
        return next;
    }

    public static int musicVolume() {
        return musicVolume;
    }

    public static void setMusicVolume(int volume) {
        musicVolume = clampVolume(volume);
    }

    public static int sfxVolume() {
        return sfxVolume;
    }

    public static void setSfxVolume(int volume) {
        sfxVolume = clampVolume(volume);
    }

    public static boolean isMuted() {
        return muted;
    }

    public static void setMuted(boolean value) {
        muted = value;
    }

    /** 切换静音并返回新状态。 */
    public static boolean toggleMuted() {
        muted = !muted;
        return muted;
    }

    /** 音频设备是否成功打开（供界面显示提示；失败时所有播放请求都安全地无效果）。 */
    public static boolean isAvailable() {
        return available;
    }

    /** 是否已启动过（测试与诊断用）。 */
    public static boolean isStarted() {
        return started;
    }

    private static int clampVolume(int v) {
        return Math.max(0, Math.min(100, v));
    }

    // ===================== 音频线程 =====================

    private static void run() {
        SourceDataLine line = null;
        boolean realDevice = false;
        AudioFormat format = new AudioFormat(SAMPLE_RATE, 16, CHANNELS, true, false);
        try {
            line = AudioSystem.getSourceDataLine(format);
            line.open(format, BLOCK_FRAMES * CHANNELS * 2 * OUT_BUFFER_BLOCKS);
            line.start();
            available = true;
            realDevice = true;
            LOG.info("音频输出已打开：{}Hz 立体声，缓冲 {} 帧（约 {}ms）",
                    SAMPLE_RATE, BLOCK_FRAMES * OUT_BUFFER_BLOCKS,
                    Math.round(BLOCK_FRAMES * OUT_BUFFER_BLOCKS * 1000.0 / SAMPLE_RATE));
        } catch (Throwable t) {
            // 没有声卡 / 被占用 / 安全策略拒绝：不退出线程，改为按节拍空写，让歌单 / 暂停等状态照常推进
            LOG.warn("音频输出不可用，将静默运行（界面状态照常更新）: {}", t.toString());
            available = false;
            line = null;
        }

        MusicStream stream = null;
        int streamIndex = -1;
        float fade = 0f;
        int pendingIndex = -1;
        final List<Voice> active = new ArrayList<>();
        final float[] musicBuf = new float[BLOCK_FRAMES * CHANNELS];
        final float[] mixBuf = new float[BLOCK_FRAMES * CHANNELS];
        final byte[] out = new byte[BLOCK_FRAMES * CHANNELS * 2];

        try {
            while (true) {
                // 1) 处理来自 EDT 的命令
                int p = PENDING_PLAY.getAndSet(-1);
                if (p >= 0 && p < playlist.size()) {
                    pendingIndex = p;
                    paused = false;
                }
                if (PENDING_TOGGLE_PAUSE.getAndSet(false) && stream != null && pendingIndex < 0) {
                    paused = !paused;
                }

                // 2) 目标音量：只有加载了曲子、未暂停、未静音且没有待切歌时才发声
                boolean wantPlay = stream != null && !paused && !muted && pendingIndex < 0;
                fade = wantPlay ? Math.min(1f, fade + FADE_STEP) : Math.max(0f, fade - FADE_STEP);

                // 3) 淡出到 0 后真正换曲；坏文件自动跳过尝试下一首，最多试完整个歌单
                if (fade <= 0f && pendingIndex >= 0) {
                    closeQuietly(stream);
                    stream = null;
                    fade = 0f;
                    int target = pendingIndex;
                    pendingIndex = -1;
                    int n = playlist.size();
                    int tries = 0;
                    while (tries < n && target >= 0 && target < n) {
                        try {
                            stream = openStream(playlist.get(target));
                            streamIndex = target;
                            currentIndex = target;
                            break;
                        } catch (Exception | LinkageError e) {
                            // LinkageError：例如脱离依赖直接 java -jar 运行时缺少 JLayer，跳过该曲而不是让音频线程退出
                            LOG.warn("无法播放 {}: {}", playlist.get(target).getFileName(), e.toString());
                            stream = null;
                            tries++;
                            target = chooseNext(target, loopMode, n);
                        }
                    }
                    if (stream == null) {
                        currentIndex = -1;
                    }
                }

                // 4) 读一段 BGM 并乘上淡入淡出系数与音乐音量
                Arrays.fill(musicBuf, 0f);
                if (stream != null && fade > 0f) {
                    int got = stream.read(musicBuf);
                    if (got <= 0) {
                        int n = playlist.size();
                        int next = chooseNext(streamIndex, loopMode, n);
                        pendingIndex = next >= 0 ? next : streamIndex;
                    } else {
                        float gain = fade * (musicVolume / 100f) * MUSIC_GAIN;
                        int samples = got * CHANNELS;
                        for (int i = 0; i < samples; i++) {
                            musicBuf[i] *= gain;
                        }
                    }
                }

                // 5) 叠加音效（单声道复制到左右声道）
                System.arraycopy(musicBuf, 0, mixBuf, 0, mixBuf.length);
                if (muted || sfxVolume <= 0) {
                    PENDING_VOICES.clear();
                    active.clear();
                } else {
                    Voice incoming;
                    while ((incoming = PENDING_VOICES.poll()) != null) {
                        if (active.size() < MAX_ACTIVE_VOICES) {
                            active.add(incoming);
                        }
                    }
                    for (int vi = active.size() - 1; vi >= 0; vi--) {
                        Voice voice = active.get(vi);
                        short[] data = voice.data;
                        int idx = voice.pos;
                        int len = data.length;
                        float vol = voice.volume;
                        for (int f = 0; f < BLOCK_FRAMES && idx < len; f++, idx++) {
                            float s = (data[idx] / 32768f) * vol;
                            mixBuf[f * CHANNELS] += s;
                            mixBuf[f * CHANNELS + 1] += s;
                        }
                        voice.pos = idx;
                        if (idx >= len) {
                            active.remove(vi);
                        }
                    }
                }

                // 6) 转成 16-bit PCM 写声卡（硬限幅到 [-1,1]，避免叠加过载爆音）
                for (int i = 0; i < mixBuf.length; i++) {
                    float x = mixBuf[i];
                    if (x > 1f) {
                        x = 1f;
                    } else if (x < -1f) {
                        x = -1f;
                    }
                    int s = Math.round(x * 32767f);
                    out[i * 2] = (byte) (s & 0xff);
                    out[i * 2 + 1] = (byte) ((s >> 8) & 0xff);
                }
                if (realDevice) {
                    line.write(out, 0, out.length);
                } else {
                    // 无声卡：按一个输出块（256 帧 ≈ 5.8ms）的时长休眠，保持与真实播放相近的推进节奏
                    try {
                        Thread.sleep(6L);
                    } catch (InterruptedException ie) {
                        Thread.currentThread().interrupt();
                        return;
                    }
                }
            }
        } catch (Throwable t) {
            LOG.warn("音频线程异常退出，游戏将静音运行: {}", t.toString());
            available = false;
        } finally {
            closeQuietly(stream);
            if (line != null) {
                try {
                    line.stop();
                    line.close();
                } catch (Throwable ignored) {
                    // 关闭失败忽略
                }
            }
        }
    }

    /** 按扩展名打开对应的流式解码器。 */
    private static MusicStream openStream(Path path) throws IOException {
        String name = path.getFileName().toString().toLowerCase(Locale.ROOT);
        if (name.endsWith(".wav")) {
            return new WavStream(path);
        }
        if (name.endsWith(".mp3")) {
            return new Mp3Stream(path);
        }
        if (!Files.isReadable(path)) {
            throw new IOException("文件不可读");
        }
        throw new IOException("不支持的音频格式");
    }

    /**
     * 计算下一首下标：单曲循环返回自身；列表循环返回下一首（末尾回到开头）；
     * 随机播放返回一首不同的曲子（歌单只有一首时返回自身）。
     */
    private static int chooseNext(int index, LoopMode mode, int size) {
        if (size <= 0 || index < 0 || index >= size) {
            return -1;
        }
        return switch (mode) {
            case ONE -> index;
            case ALL -> (index + 1) % size;
            case SHUFFLE -> {
                if (size == 1) {
                    yield index;
                }
                int r;
                do {
                    r = RANDOM.nextInt(size);
                } while (r == index);
                yield r;
            }
        };
    }

    private static void closeQuietly(MusicStream stream) {
        if (stream != null) {
            try {
                stream.close();
            } catch (RuntimeException ignored) {
                // 忽略关闭异常
            }
        }
    }
}
