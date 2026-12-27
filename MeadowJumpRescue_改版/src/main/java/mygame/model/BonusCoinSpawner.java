package mygame.model;

import java.util.List;
import java.util.Random;
import java.util.concurrent.BlockingQueue;
import java.util.function.IntSupplier;

/**
 * 金币生成器线程（限时 / 生存 / 无限沿用阶段二随机金币生成器）：
 * 每 {@code intervalMs} 在随机平台上补一枚金币，只向队列投递、不直接操作精灵列表。
 *
 * <p>关卡模式不启用本生成器：金币由 {@link LevelCatalog} 按固定点位摆放。</p>
 */
public class BonusCoinSpawner implements Runnable {

    private final BlockingQueue<Coin> queue;
    private final IntSupplier liveCoinCount;
    private final int maxCoins;
    private final int intervalMs;
    private final List<GameConfig.Platform> platforms;
    private final Random random;

    private volatile boolean running = true;
    private volatile Thread thread;

    public BonusCoinSpawner(BlockingQueue<Coin> queue, IntSupplier liveCoinCount,
                            int maxCoins, int intervalMs,
                            List<GameConfig.Platform> platforms, Random random) {
        this.queue = queue;
        this.liveCoinCount = liveCoinCount;
        this.maxCoins = Math.max(0, maxCoins);
        this.intervalMs = Math.max(1, intervalMs);
        this.platforms = platforms == null ? List.of() : platforms;
        this.random = random == null ? new Random() : random;
    }

    /** 启动独立线程（名为 coin-spawner）。 */
    public void start() {
        Thread t = new Thread(this, "coin-spawner");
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
            while (running) {
                Thread.sleep(intervalMs);
                if (!running) {
                    break;
                }
                if (liveCoinCount.getAsInt() >= maxCoins) {
                    continue;
                }
                queue.add(makeCoin());
                if (liveCoinCount.getAsInt() < maxCoins / 2) {
                    // 金币偏少时额外补一枚（重新随机位置，避免与上一枚重叠）
                    queue.add(makeCoin());
                }
            }
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }

    /** 随机平台上方 6 像素处生成一枚金币。 */
    public Coin makeCoin() {
        if (platforms.isEmpty()) {
            // 兜底：没有平台时放在地面上方
            int x = random.nextInt(GameConfig.WORLD_WIDTH - Coin.SIZE);
            return new Coin(x, GameConfig.GROUND_TOP - Coin.SIZE - 6);
        }
        GameConfig.Platform p = platforms.get(random.nextInt(platforms.size()));
        int x = p.x() + random.nextInt(Math.max(1, p.width() - Coin.SIZE));
        int y = p.y() - Coin.SIZE - 6;
        return new Coin(x, y);
    }

    public void stop() {
        running = false;
        Thread t = thread;
        if (t != null) {
            t.interrupt();
        }
    }

    /** 停止并等待线程退出（最多 1 秒）。 */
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
}
