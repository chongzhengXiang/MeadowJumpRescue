package mygame.model;

import java.util.List;
import java.util.Random;
import java.util.concurrent.BlockingQueue;
import java.util.function.IntSupplier;
import java.util.function.LongSupplier;

/**
 * 敌人生成器线程：只往 {@link BlockingQueue} 投递新对象，不直接操作精灵列表。
 *
 * <p>规则（表 6 / 表 6-1）：
 * <ul>
 *   <li>限时 / 生存：按权重随机选种类，每 {@code spawnIntervalMs} 尝试生成 1 只（未超同屏上限才生成）；</li>
 *   <li>无限：间隔 8s 起步、每 4s 减 1s、下限 2s；</li>
 *   <li>关卡：开局立即生成 1 只，之后每 {@code spawnIntervalMs} 从剩余配额中随机生成 1 只，
 *       未超过同屏上限时生成，配额用尽后线程退出。</li>
 * </ul>
 * 生成位置：蝙蝠只刷在空域带（y=80..280）；乌龟、史莱姆、刺猬只刷在地面或平台顶。</p>
 */
public class EnemySpawner implements Runnable {

    private final BlockingQueue<Enemy> queue;
    /** 当前场上敌人数（含预警中、不含缩壳），由控制器提供。 */
    private final IntSupplier liveEnemyCount;
    /** 当前场上蝙蝠数（含预警中、未死亡），用于蝙蝠同屏数量上限；未提供时视为 0。 */
    private final IntSupplier liveBatCount;
    private final GameMode mode;
    private final StageSpec stage;
    private final SpawnQuota quota;
    private final List<GameConfig.Platform> platforms;
    private final LongSupplier elapsedMs;
    private final Random random;
    private final int maxOnScreen;
    private final double speedScale;

    private volatile boolean running = true;
    private volatile Thread thread;
    private int spawnedTotal = 0;
    /** 测试与日志：记录生成总数（线程安全读）。 */
    private volatile int spawnedCount = 0;

    /** 非关卡模式构造器（不限制蝙蝠数量，测试用）。 */
    public EnemySpawner(BlockingQueue<Enemy> queue, IntSupplier liveEnemyCount, GameMode mode,
                        List<GameConfig.Platform> platforms, LongSupplier elapsedMs, Random random) {
        this(queue, liveEnemyCount, () -> 0, mode, platforms, elapsedMs, random);
    }

    /** 非关卡模式构造器（带蝙蝠同屏计数）。 */
    public EnemySpawner(BlockingQueue<Enemy> queue, IntSupplier liveEnemyCount, IntSupplier liveBatCount,
                        GameMode mode, List<GameConfig.Platform> platforms, LongSupplier elapsedMs,
                        Random random) {
        if (mode == null || mode.isLevelMode()) {
            throw new IllegalArgumentException("non-level mode required");
        }
        this.queue = queue;
        this.liveEnemyCount = liveEnemyCount;
        this.liveBatCount = liveBatCount == null ? () -> 0 : liveBatCount;
        this.mode = mode;
        this.stage = null;
        this.quota = new SpawnQuota();
        this.platforms = platforms == null ? List.of() : platforms;
        this.elapsedMs = elapsedMs == null ? () -> 0L : elapsedMs;
        this.random = random == null ? new Random() : random;
        this.maxOnScreen = mode.maxEnemies();
        this.speedScale = 1.0;
    }

    /** 关卡模式构造器（不限制蝙蝠数量，测试用）。 */
    public EnemySpawner(BlockingQueue<Enemy> queue, IntSupplier liveEnemyCount, StageSpec stage,
                        SpawnQuota quota, List<GameConfig.Platform> platforms,
                        LongSupplier elapsedMs, Random random) {
        this(queue, liveEnemyCount, () -> 0, stage, quota, platforms, elapsedMs, random);
    }

    /** 关卡模式构造器（带蝙蝠同屏计数）。 */
    public EnemySpawner(BlockingQueue<Enemy> queue, IntSupplier liveEnemyCount, IntSupplier liveBatCount,
                        StageSpec stage, SpawnQuota quota, List<GameConfig.Platform> platforms,
                        LongSupplier elapsedMs, Random random) {
        if (stage == null) {
            throw new IllegalArgumentException("stage required");
        }
        this.queue = queue;
        this.liveEnemyCount = liveEnemyCount;
        this.liveBatCount = liveBatCount == null ? () -> 0 : liveBatCount;
        this.mode = GameMode.LEVELS;
        this.stage = stage;
        this.quota = quota == null ? new SpawnQuota(stage.quota()) : quota;
        this.platforms = platforms == null ? List.of() : platforms;
        this.elapsedMs = elapsedMs == null ? () -> 0L : elapsedMs;
        this.random = random == null ? new Random() : random;
        this.maxOnScreen = stage.maxOnScreen();
        this.speedScale = stage.speedScale();
    }

    /** 启动独立线程（名为 enemy-spawner）。 */
    public void start() {
        Thread t = new Thread(this, "enemy-spawner");
        t.setDaemon(true);
        thread = t;
        t.start();
    }

    public Thread thread() {
        return thread;
    }

    @Override
    public void run() {
        try {
            if (stage != null) {
                // 开局立即生成 1 只（仍走队列，由控制器在下一帧排空并进入 0.6s 预警）
                spawnOne();
                long interval = Math.max(1, stage.spawnIntervalMs());
                while (running && !quota.exhausted()) {
                    Thread.sleep(interval);
                    if (!running) {
                        break;
                    }
                    if (spawnIfRoom()) {
                        // 生成成功
                    }
                    if (quota.exhausted()) {
                        break;
                    }
                }
            } else {
                while (running) {
                    long interval = currentIntervalMs();
                    Thread.sleep(interval);
                    if (!running) {
                        break;
                    }
                    spawnIfRoom();
                }
            }
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }

    /** 半开区间 [0, n) 的随机数；n<=0 时返回 0。 */
    private int nextInt(int n) {
        return n <= 0 ? 0 : random.nextInt(n);
    }

    /** 当前刷怪间隔（毫秒）：限时/生存固定；无限 8s 起步每 4s 减 1s，下限 2s。 */
    public long currentIntervalMs() {
        if (mode != GameMode.ENDLESS || stage != null) {
            return mode.spawnIntervalMs();
        }
        long elapsed = Math.max(0L, elapsedMs.getAsLong());
        long steps = elapsed / GameMode.ENDLESS_DECAY_STEP_MS;
        long interval = GameMode.ENDLESS_START_INTERVAL_MS - steps * 1000L;
        return Math.max(GameMode.ENDLESS_MIN_INTERVAL_MS, interval);
    }

    /** 未超过同屏上限时才生成一只；返回是否生成成功。 */
    boolean spawnIfRoom() {
        if (liveEnemyCount.getAsInt() >= maxOnScreen) {
            return false;
        }
        return spawnOne();
    }

    /** 生成一只并放入队列；配额不足时返回 false。 */
    boolean spawnOne() {
        EnemyKind kind = pickKind();
        if (kind == null) {
            return false;
        }
        if (!quota.take(kind)) {
            return false;
        }
        queue.add(create(kind));
        spawnedTotal++;
        spawnedCount = spawnedTotal;
        return true;
    }

    /**
     * 选种类：关卡按剩余配额加权随机；非关卡按表 6 权重随机。
     * 场上蝙蝠达到 {@link GameConfig#MAX_BATS_ON_SCREEN} 时不再选蝙蝠（其余种类照常）。
     */
    private EnemyKind pickKind() {
        boolean batFull = liveBatCount.getAsInt() >= GameConfig.MAX_BATS_ON_SCREEN;
        if (stage != null) {
            List<EnemyKind> avail = quota.available();
            if (batFull) {
                avail = avail.stream().filter(k -> k != EnemyKind.BAT).toList();
            }
            if (avail.isEmpty()) {
                return null;
            }
            int total = 0;
            for (EnemyKind k : avail) {
                total += quota.remaining(k);
            }
            int roll = random.nextInt(total);
            for (EnemyKind k : avail) {
                roll -= quota.remaining(k);
                if (roll < 0) {
                    return k;
                }
            }
            return avail.get(avail.size() - 1);
        }
        int[] weights = mode.weights();
        if (batFull) {
            weights[EnemyKind.BAT.ordinal()] = 0;
        }
        int total = 0;
        for (int w : weights) {
            total += Math.max(0, w);
        }
        if (total <= 0) {
            return null;
        }
        int roll = random.nextInt(total);
        EnemyKind[] kinds = EnemyKind.values();
        for (int i = 0; i < kinds.length; i++) {
            roll -= Math.max(0, weights[i]);
            if (roll < 0) {
                return kinds[i];
            }
        }
        return EnemyKind.HEDGEHOG;
    }

    /** 按种类创建并定位敌人。蝙蝠：随机相位 / 振幅 / 周期 / 中心高度，整条轨迹不高于玩家地面起跳可达高度。 */
    Enemy create(EnemyKind kind) {
        Enemy enemy;
        switch (kind) {
            case BAT -> {
                int x = nextInt(GameConfig.WORLD_WIDTH - Bat.WIDTH + 1);
                int ampMax = GameConfig.BAT_SINE_AMPLITUDE;
                int ampMin = GameConfig.BAT_SINE_AMPLITUDE_MIN;
                int amp = ampMin + nextInt(ampMax - ampMin + 1);
                // 以最大振幅留边：任意随机振幅下轨迹都完整留在 [BAT_BAND_TOP, BAT_BAND_BOTTOM] 内
                int low = GameConfig.BAT_BAND_TOP + ampMax;
                int high = GameConfig.BAT_BAND_BOTTOM - ampMax - Bat.HEIGHT;
                int y = low + nextInt(Math.max(1, high - low + 1));
                int span = GameConfig.BAT_SINE_PERIOD_MAX - GameConfig.BAT_SINE_PERIOD_MIN;
                int period = GameConfig.BAT_SINE_PERIOD_MIN + nextInt(span + 1);
                double phase = random.nextDouble() * period;
                int dir = random.nextBoolean() ? 1 : -1;
                enemy = new Bat(x, y, dir, phase, amp, period);
            }
            case TURTLE -> {
                int[] pos = groundOrPlatformPosition(Turtle.WIDTH, Turtle.HEIGHT);
                enemy = new Turtle(pos[0], pos[1], random.nextBoolean() ? 1 : -1);
            }
            case SLIME -> {
                int[] pos = groundOrPlatformPosition(Slime.WIDTH, Slime.HEIGHT);
                enemy = new Slime(pos[0], pos[1], random);
            }
            case HEDGEHOG -> {
                int[] pos = groundOrPlatformPosition(Hedgehog.WIDTH, Hedgehog.HEIGHT);
                enemy = new Hedgehog(pos[0], pos[1], random.nextBoolean() ? 1 : -1);
            }
            default -> throw new IllegalStateException("unknown kind " + kind);
        }
        enemy.setPlatforms(platforms);
        enemy.setSpeedScale(speedScale);
        return enemy;
    }

    /**
     * 地面或平台顶的落点：宽度足够容纳的地面/平台各有一半概率被选中；
     * 没有合适平台时退回地面。
     *
     * @return {x, y}（左上角，脚底正好贴住支撑面）
     */
    int[] groundOrPlatformPosition(int width, int height) {
        boolean canUsePlatform = !platforms.isEmpty();
        if (canUsePlatform) {
            List<GameConfig.Platform> fit = platforms.stream()
                    .filter(p -> p.width() >= width)
                    .toList();
            if (!fit.isEmpty() && random.nextBoolean()) {
                GameConfig.Platform p = fit.get(random.nextInt(fit.size()));
                int x = p.x() + nextInt(p.width() - width + 1);
                return new int[]{x, p.y() - height};
            }
        }
        int x = nextInt(GameConfig.WORLD_WIDTH - width + 1);
        return new int[]{x, GameConfig.GROUND_TOP - height};
    }

    public void stop() {
        running = false;
        Thread t = thread;
        if (t != null) {
            t.interrupt();
        }
    }

    /** 停止并等待线程退出（最多 1 秒），避免重开时残留线程。 */
    public void stopAndJoin() {
        stop();
        Thread t = thread;
        if (t != null && t != Thread.currentThread()) {
            try {
                t.join(1000);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
            }
        }
    }

    public boolean isRunning() {
        return running;
    }

    /** 已生成（含仍在队列中）的累计数量。 */
    public int spawnedCount() {
        return spawnedCount;
    }

    SpawnQuota quota() {
        return quota;
    }
}
