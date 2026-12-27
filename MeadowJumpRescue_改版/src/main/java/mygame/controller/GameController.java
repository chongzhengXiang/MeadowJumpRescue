package mygame.controller;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;
import java.util.concurrent.BlockingQueue;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.locks.LockSupport;
import mygame.model.Ball;
import mygame.model.BonusCoinSpawner;
import mygame.model.Coin;
import mygame.model.Enemy;
import mygame.model.EnemySpawner;
import mygame.model.EnemyKind;
import mygame.model.GameConfig;
import mygame.model.GameMode;
import mygame.model.GameState;
import mygame.model.GameState.Outcome;
import mygame.model.GhostRecorder;
import mygame.model.GhostTrace;
import mygame.model.LevelCatalog;
import mygame.model.Particle;
import mygame.model.Platforms;
import mygame.model.Player;
import mygame.model.SpawnQuota;
import mygame.model.Sprite;
import mygame.model.StageSpec;

/**
 * 游戏控制器：固定 1/60s 逻辑帧循环、输入采集、碰撞与踩踏判定、结束判定与快照发布。
 *
 * <p>线程约定（改版需求说明书 七（一））：
 * <ul>
 *   <li>{@code game-loop} 线程是唯一允许修改 {@link GameState} 的线程；</li>
 *   <li>敌人 / 金币两条生成器线程只向 {@link BlockingQueue} 投递新对象；</li>
 *   <li>EDT 只读 {@link #snapshot()} 发布的只读快照；本类不引用任何 Swing / AWT 类。</li>
 * </ul>
 * 测试时可不调用 {@link #start()}，直接调用 {@link #stepFrame()} 手动跑帧（无界面、可重复）。</p>
 */
public class GameController {

    private final GameMode mode;
    private final StageSpec stage;
    private final GameState state;
    private final Player player;
    private final List<GameConfig.Platform> platforms;
    private final InputState input = new InputState();
    private final Random random;

    /** 生成器 → 控制器的队列（帧内步 2 排空）。 */
    private final BlockingQueue<Enemy> enemyQueue = new LinkedBlockingQueue<>();
    private final BlockingQueue<Coin> coinQueue = new LinkedBlockingQueue<>();

    private final SpawnQuota quota;
    private final EnemySpawner enemySpawner;
    private final BonusCoinSpawner coinSpawner;

    private final int spawnX;
    private final int spawnY;
    private final int maxOnScreen;
    private final double speedScale;

    /** 本帧是否成功起跳 / 落地（每帧开头清零，只用于发布给视图层放音效，不影响玩法）。 */
    private boolean jumpPoked;
    private boolean landPoked;
    /** 顿帧剩余帧数：>0 时本帧冻结逻辑（不推进时钟、不更新），只递减并重发快照。 */
    private int hitstopFrames;
    /** 震屏剩余帧数：>0 时随快照发布，视图层据此偏移场景（不影响 HUD 与判定）。 */
    private int shakeFrames;
    /** 幽灵轨迹：非空时每帧在快照里发布对应帧的位置，供视图层画半透明的「过去的自己」。 */
    private GhostTrace ghost;
    /** 本局录制：每帧记录玩家位置，结束时冻结成轨迹用于下次回放。 */
    private final GhostRecorder ghostRecorder = new GhostRecorder();
    /** 已录制的最后一帧帧号：顿帧 / 结算后重发同一帧快照时不重复记录。 */
    private long lastRecordedFrame = -1;
    /** 落地音效的最小下落速度：轻贴地面（如下潜 1px、复活落回）不响，正常下落才响。 */
    private static final double LAND_SOUND_MIN_FALL_SPEED = 4.0;

    private volatile FrameSnapshot snapshot;
    private volatile boolean running = false;
    private volatile Thread loopThread;
    private long framesStepped = 0;
    /**
     * 本局场景随机种子（仅视图层选场景用，不影响玩法）：关卡模式为 0（按关号固定场景），
     * 其他模式每构造一个控制器（即每开一局）抽一次。用独立的随机源，不占用玩法随机流，
     * 保证注入种子的测试可复现。
     */
    private final int sceneSeed;

    public GameController(GameMode mode, StageSpec stage) {
        this(mode, stage, new Random());
    }

    /** 可注入随机种子，方便测试复现。 */
    public GameController(GameMode mode, StageSpec stage, Random random) {
        if (mode == null) {
            throw new IllegalArgumentException("mode must not be null");
        }
        if (mode.isLevelMode() && stage == null) {
            throw new IllegalArgumentException("LEVELS mode requires a StageSpec");
        }
        this.mode = mode;
        this.stage = mode.isLevelMode() ? stage : null;
        this.random = random == null ? new Random() : random;
        this.sceneSeed = mode.isLevelMode() ? 0 : java.util.concurrent.ThreadLocalRandom.current().nextInt(1, Integer.MAX_VALUE);
        this.state = new GameState(mode, this.stage);
        this.platforms = LevelCatalog.platformsFor(this.stage != null ? this.stage.layoutId() : mode.layoutId());
        this.spawnX = (GameConfig.WORLD_WIDTH - Player.WIDTH) / 2;
        this.spawnY = GameConfig.GROUND_TOP - Player.HEIGHT;
        this.maxOnScreen = this.stage != null ? this.stage.maxOnScreen() : mode.maxEnemies();
        this.speedScale = this.stage != null ? this.stage.speedScale() : 1.0;

        // 玩家：开局站在出生点地面
        this.player = new Player(spawnX, spawnY);
        this.player.onGround = true;
        this.state.add(player);

        // 关卡模式固定金币：开局即可见、不消失；非关卡模式靠随机金币生成器
        if (this.stage != null) {
            for (Coin c : LevelCatalog.coinsFor(this.stage.number())) {
                this.state.add(c);
            }
        }

        // 石球：按模式 / 关卡配置数量摆放
        this.quota = this.stage != null ? new SpawnQuota(this.stage.quota()) : new SpawnQuota();
        int balls = this.stage != null ? this.stage.ballCount() : mode.ballCount();
        addBalls(balls);

        // 生成器（线程在 start() 时才启动；测试手动 stepFrame 时不启动）
        if (this.stage != null) {
            this.enemySpawner = new EnemySpawner(enemyQueue, state::liveEnemyCount, state::liveBatCount,
                    this.stage, quota, platforms, () -> (long) state.getLogicalMs(), this.random);
            this.coinSpawner = null;
        } else {
            this.enemySpawner = new EnemySpawner(enemyQueue, state::liveEnemyCount, state::liveBatCount,
                    mode, platforms, () -> (long) state.getLogicalMs(), this.random);
            this.coinSpawner = new BonusCoinSpawner(coinQueue, state::liveCoinCount,
                    GameConfig.MAX_COINS, (int) GameConfig.COIN_SPAWN_MS, platforms, this.random);
        }
        publish();
    }

    /** 摆放石球：最多 2 个（无限模式 2 个，限时/生存/关卡 1 个）。 */
    private void addBalls(int count) {
        if (count >= 1) {
            Ball b = new Ball(180, 250, GameConfig.BALL_SPEED_FAST, GameConfig.BALL_SPEED_SLOW,
                    0x6B7280, GameConfig.WORLD_WIDTH, GameConfig.WORLD_HEIGHT);
            state.add(b);
        }
        if (count >= 2) {
            Ball b = new Ball(600, 180, -GameConfig.BALL_SPEED_SLOW, GameConfig.BALL_SPEED_FAST,
                    0x6B7280, GameConfig.WORLD_WIDTH, GameConfig.WORLD_HEIGHT);
            state.add(b);
        }
    }

    // ===================== 生命周期 =====================

    /** 启动游戏循环线程与两条生成器线程。 */
    public synchronized void start() {
        if (running) {
            return;
        }
        running = true;
        enemySpawner.start();
        if (coinSpawner != null) {
            coinSpawner.start();
        }
        Thread t = new Thread(this::loop, "game-loop");
        t.setDaemon(true);
        loopThread = t;
        t.start();
    }

    /** 停止循环与生成器线程（幂等；等待线程退出，避免重开时泄漏）。 */
    public void stop() {
        running = false;
        Thread t = loopThread;
        if (t != null && t != Thread.currentThread()) {
            t.interrupt();
            try {
                t.join(1000);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
            }
        }
        enemySpawner.stopAndJoin();
        if (coinSpawner != null) {
            coinSpawner.stopAndJoin();
        }
    }

    private void loop() {
        long last = System.nanoTime();
        long accumulator = 0;
        try {
            while (running) {
                long now = System.nanoTime();
                accumulator += now - last;
                last = now;
                int steps = 0;
                while (accumulator >= GameConfig.FRAME_NANOS
                        && steps < GameConfig.MAX_CATCHUP_FRAMES && running) {
                    stepFrame();
                    accumulator -= GameConfig.FRAME_NANOS;
                    steps++;
                    if (state.isGameOver()) {
                        running = false;
                        break;
                    }
                }
                // 超过 3 帧的欠账直接丢弃，防止卡顿后的连锁补帧
                if (steps >= GameConfig.MAX_CATCHUP_FRAMES && accumulator >= GameConfig.FRAME_NANOS) {
                    accumulator %= GameConfig.FRAME_NANOS;
                }
                if (!running) {
                    break;
                }
                if (steps == 0) {
                    long waitNs = Math.min(GameConfig.FRAME_NANOS - accumulator, 5_000_000L);
                    LockSupport.parkNanos(Math.max(100_000L, waitNs));
                    if (Thread.interrupted()) {
                        break;
                    }
                }
            }
        } finally {
            running = false;
            enemySpawner.stopAndJoin();
            if (coinSpawner != null) {
                coinSpawner.stopAndJoin();
            }
        }
    }

    // ===================== 每帧 10 步 =====================

    /**
     * 执行一帧（表 12 的十步顺序）。公开以便测试与调试直接驱动。
     */
    public void stepFrame() {
        jumpPoked = false;
        landPoked = false;
        if (state.isGameOver()) {
            publish();
            return;
        }
        // 顿帧：踩踏命中瞬间冻结逻辑若干帧（时钟不走、精灵不动），只让震屏继续衰减
        if (hitstopFrames > 0) {
            hitstopFrames--;
            tickShake();
            publish();
            return;
        }
        tickShake();
        // 步 1：输入快照（清掉跳跃边沿与主动结算请求）
        FrameInput in = input.snapshot();
        // 步 2：排空生成队列（校验同屏上限，进入 0.6s 落点预警）
        drainQueues();
        // 步 3：清理上一帧死亡精灵、逻辑时钟推进 1 帧
        state.removeDead();
        state.tick(GameConfig.FRAME_MS);
        double now = state.getLogicalMs();
        // 步 4：输入作用于玩家
        applyInput(in);
        // 步 5：全量更新（prevY 在 move 中定格）
        state.update(1.0);
        // 记录落地前状态：空中 → 地面且下落速度足够时，本帧发布 justLanded
        boolean airborneBeforeLanding = !player.onGround;
        double fallSpeedBeforeLanding = player.vy;
        // 步 6：平台落地与夹回世界
        resolveLandingAndClamp();
        if (airborneBeforeLanding && player.onGround && fallSpeedBeforeLanding >= LAND_SOUND_MIN_FALL_SPEED) {
            landPoked = true;
        }
        // 步 7：交互判定（金币 → 敌人 → 石球）
        interactions();
        // 步 8：寿命与计时器
        tickTimers(now);
        // 步 9：结束判定
        settle(in, now);
        // 步 10：发布只读快照
        publish();
        framesStepped++;
    }

    /** 震屏计时器：每帧递减 1，直到归零（顿帧期间也照常递减，震感不会停在半途）。 */
    private void tickShake() {
        if (shakeFrames > 0) {
            shakeFrames--;
        }
    }

    // ---------- 步 2 ----------

    private void drainQueues() {
        Coin coin;
        while ((coin = coinQueue.poll()) != null) {
            if (state.liveCoinCount() < GameConfig.MAX_COINS) {
                state.add(coin);
            }
        }
        Enemy enemy;
        while ((enemy = enemyQueue.poll()) != null) {
            if (state.liveEnemyCount() >= maxOnScreen
                    || (enemy.kind == EnemyKind.BAT
                        && state.liveBatCount() >= GameConfig.MAX_BATS_ON_SCREEN)) {
                // 超过同屏上限或蝙蝠数量上限：丢弃并归还配额
                quota.giveBack(enemy.kind);
                continue;
            }
            enemy.setPlatforms(platforms);
            enemy.setSpeedScale(speedScale);
            // 出生时刻记为排空当帧的逻辑时钟：寿命 900 帧（含出生帧）
            enemy.bornAtMs = state.getLogicalMs();
            enemy.spawned = false;
            enemy.warningFrames = GameConfig.SPAWN_WARNING_FRAMES;
            enemy.newThisFrame = true;
            state.add(enemy);
        }
    }

    // ---------- 步 4 ----------

    private void applyInput(FrameInput in) {
        if (player.isStunned()) {
            // 硬直期间忽略移动、跳跃、冲刺与下潜输入，水平速度清零；重力照常
            player.vx = 0;
            return;
        }
        // 左右互斥：同时按住视为停止
        int dir = 0;
        if (in.left() && !in.right()) {
            dir = -1;
        } else if (in.right() && !in.left()) {
            dir = 1;
        }
        player.setSprinting(in.sprint());
        if (dir != 0) {
            player.setMoveVelocity(dir * (in.sprint() ? GameConfig.SPRINT_SPEED : GameConfig.PLAYER_SPEED));
        } else {
            player.setMoveVelocity(0);
        }
        if (in.jump()) {
            // 跳跃缓冲：空中按下也先记下，落地后 JUMP_BUFFER_FRAMES 帧内自动起跳
            player.jumpBufferFrames = GameConfig.JUMP_BUFFER_FRAMES;
        }
        // 统一走 jump()：在地面或土狼窗口内起跳，成功则顺带清空缓冲
        if (player.jumpBufferFrames > 0 && player.jump()) {
            jumpPoked = true;
        }
        if (in.down()) {
            // 站在单向平台（草方块）上按住 ↓ / S：向下穿落一层；否则空中按住仍为下潜加速
            boolean dropped = player.onGround
                    && player.dropThrough(Platforms.supportingPlatform(player, platforms));
            if (!dropped) {
                player.fastFall();
            }
        }
    }

    // ---------- 步 6 ----------

    private void resolveLandingAndClamp() {
        Platforms.resolveVertical(player, platforms);
        state.clampToWorld(player);
        for (Sprite s : state.sprites()) {
            if (s instanceof Enemy e) {
                if (e.usesGravity()) {
                    Platforms.resolveVertical(e, platforms);
                }
                state.clampToWorld(e);
            }
        }
    }

    // ---------- 步 7 ----------

    private boolean isActiveEnemy(Enemy e) {
        return e.alive && e.spawned && !e.isShell();
    }

    private void interactions() {
        // 1) 金币：先于敌人、石球；无敌期间照常拾取
        for (Sprite s : state.sprites()) {
            if (s instanceof Coin c && c.alive && player.intersects(c)) {
                state.collectCoin(c);
            }
        }
        // 2) 敌人：玩家无敌时整段跳过
        if (!player.isInvincible()) {
            Enemy stompTarget = null;
            for (Sprite s : state.sprites()) {
                if (s instanceof Enemy e && isActiveEnemy(e) && player.intersects(e) && canStomp(e)) {
                    stompTarget = e;
                    break;
                }
            }
            if (stompTarget != null) {
                state.stomp(stompTarget);
                // 顿帧 + 震屏：命中瞬间定格几帧再弹起，打击感来源
                hitstopFrames = GameConfig.STOMP_HITSTOP_FRAMES;
                shakeFrames = GameConfig.SHAKE_FRAMES;
                player.vy = GameConfig.STOMP_BOUNCE;
                player.onGround = false;
            }
            for (Sprite s : state.sprites()) {
                if (s == stompTarget) {
                    continue;
                }
                if (s instanceof Enemy e && isActiveEnemy(e) && player.intersects(e)) {
                    if (player.isInvincible() || state.isOutOfLives()) {
                        break;
                    }
                    handleContact(e);
                    if (player.isInvincible() || state.isOutOfLives()) {
                        break;
                    }
                }
            }
        }
        // 3) 石球：无敌时跳过；只推开玩家、不吃分、不扣血
        if (!player.isInvincible()) {
            for (Sprite s : state.sprites()) {
                if (s instanceof Ball b && player.intersects(b)) {
                    pushByBall(b);
                }
            }
        }
    }

    /** 踩踏四条件：下落中、上一帧脚底不高于敌人顶部、当前帧相交、敌人可踩。 */
    private boolean canStomp(Enemy e) {
        return player.vy > 0
                && player.prevY + player.height <= e.y
                && e.canBeStomped();
    }

    private void handleContact(Enemy e) {
        shakeFrames = GameConfig.SHAKE_FRAMES; // 受击震屏：让玩家立刻意识到扣血 / 硬直
        switch (mode.contactPolicy()) {
            case KNOCKBACK -> {
                knockbackPlayer(e);
                player.beginStun(GameConfig.KNOCKBACK_STUN_FRAMES);
                player.beginInvincible(GameConfig.KNOCKBACK_IFRAME_FRAMES);
            }
            case DRAIN_RESPAWN -> {
                state.loseLife();
                if (!state.isOutOfLives()) {
                    player.respawnAt(spawnX, spawnY);
                    player.beginInvincible(GameConfig.INVINCIBLE_FRAMES);
                }
            }
            case DRAIN_IN_PLACE -> {
                state.loseLife();
                knockbackPlayer(e);
                player.beginStun(GameConfig.KNOCKBACK_STUN_FRAMES);
                player.beginInvincible(GameConfig.INVINCIBLE_FRAMES);
            }
        }
    }

    /** 击退 18px：向远离敌人水平中心的方向；中心重合时取玩家当前朝向的反方向。 */
    private void knockbackPlayer(Enemy e) {
        int pc = player.x + player.width / 2;
        int ec = e.x + e.width / 2;
        int dir;
        if (pc > ec) {
            dir = 1;
        } else if (pc < ec) {
            dir = -1;
        } else {
            dir = player.isFacingLeft() ? 1 : -1;
        }
        player.x += dir * GameConfig.KNOCKBACK_PIXELS;
        clampPlayerX();
        player.vx = 0;
    }

    private void clampPlayerX() {
        if (player.x < 0) {
            player.x = 0;
        }
        if (player.x > GameConfig.WORLD_WIDTH - player.width) {
            player.x = GameConfig.WORLD_WIDTH - player.width;
        }
    }

    /** 石球：双向弹开（球翻转速度，玩家沿主轴被推开 18px），不扣血、不算碰敌。 */
    private void pushByBall(Ball b) {
        int dx = (player.x + player.width / 2) - (b.x + b.width / 2);
        int dy = (player.y + player.height / 2) - (b.y + b.height / 2);
        b.bounceAwayFrom(player.bounds());
        if (Math.abs(dx) >= Math.abs(dy)) {
            int dir = dx >= 0 ? 1 : -1;
            player.x += dir * GameConfig.KNOCKBACK_PIXELS;
            clampPlayerX();
        } else {
            int dir = dy >= 0 ? 1 : -1;
            player.y += dir * GameConfig.KNOCKBACK_PIXELS;
            if (player.y < 0) {
                player.y = 0;
            }
            if (player.y > GameConfig.GROUND_TOP - player.height) {
                player.y = GameConfig.GROUND_TOP - player.height;
            }
        }
    }

    // ---------- 步 8 ----------

    private void tickTimers(double now) {
        for (Sprite s : state.sprites()) {
            if (!(s instanceof Enemy e)) {
                continue;
            }
            if (e.newThisFrame) {
                // 本帧刚排空的预警：从下一帧起才递减
                e.newThisFrame = false;
            } else if (!e.spawned && e.warningFrames > 0) {
                e.warningFrames--;
                if (e.warningFrames == 0) {
                    if (player.intersects(e)) {
                        // 预警结束时落点与玩家相交：取消生成、归还配额、移出同屏计数
                        e.alive = false;
                        quota.giveBack(e.kind);
                    } else {
                        e.spawned = true;
                    }
                }
            }
            if (e.alive && now - e.bornAtMs >= GameConfig.ENEMY_LIFETIME_MS - 1e-6) {
                e.alive = false;
            }
        }
        // 玩家计时器：从受击当帧算第 1 帧（配合步 7 生效，共 N 帧）
        if (player.stunFrames > 0) {
            player.stunFrames--;
        }
        if (player.invincibleFrames > 0) {
            player.invincibleFrames--;
        }
    }

    // ---------- 步 9 ----------

    private void settle(FrameInput in, double now) {
        if (state.isGameOver()) {
            return;
        }
        boolean settleReq = in.endRequested() || state.takeEndRequest();
        switch (mode) {
            case TIMED -> {
                if (state.isTimeUp()) {
                    state.finish(Outcome.CLEARED);
                }
            }
            case SURVIVAL -> {
                if (state.isOutOfLives()) {
                    state.finish(Outcome.CLEARED);
                }
            }
            case ENDLESS -> {
                if (settleReq) {
                    state.finish(Outcome.CLEARED);
                }
            }
            case LEVELS -> {
                boolean reached = state.hasTargetReached();
                boolean allCoins = state.allCoinsCollected();
                if (allCoins || reached) {
                    boolean reachedThisFrame = allCoins
                            || state.getTargetReachedFrame() == state.getFrameIndex();
                    if (state.isOutOfLives()) {
                        // 同帧达标（含同帧收满全部金币）优先；达标后继续游戏期间 ♥ 归零仍判失败
                        state.finish(reachedThisFrame ? Outcome.CLEARED : Outcome.FAILED);
                    } else if (allCoins) {
                        // 拾取完本关全部金币：本帧直接过关，界面随即提示是否进入下一关
                        state.finish(Outcome.CLEARED);
                    } else if (state.isTimeUp() || settleReq) {
                        state.finish(Outcome.CLEARED);
                    }
                } else if (state.isOutOfLives() || state.isTimeUp()) {
                    state.finish(Outcome.FAILED);
                }
            }
        }
    }

    // ---------- 步 10 ----------

    private void publish() {
        List<FrameSnapshot.CoinView> coins = new ArrayList<>();
        List<FrameSnapshot.EnemyView> enemies = new ArrayList<>();
        List<FrameSnapshot.BallView> balls = new ArrayList<>();
        List<FrameSnapshot.ParticleView> particles = new ArrayList<>();
        for (Sprite s : state.sprites()) {
            if (s instanceof Coin c) {
                if (c.alive) {
                    coins.add(new FrameSnapshot.CoinView(c.x, c.y));
                }
            } else if (s instanceof Enemy e) {
                if (e.alive) {
                    enemies.add(new FrameSnapshot.EnemyView(e.kind, e.x, e.y, e.width, e.height,
                            e.getFrame(), e.spawned, e.isShell(), e.facingSign() < 0, e.warningFrames));
                }
            } else if (s instanceof Ball b) {
                balls.add(new FrameSnapshot.BallView(b.x, b.y));
            } else if (s instanceof Particle p) {
                particles.add(new FrameSnapshot.ParticleView(p.x, p.y, p.tint, p.lifeRatio()));
            }
        }
        long frameIndex = state.getFrameIndex();
        FrameSnapshot.PlayerView pv = new FrameSnapshot.PlayerView(
                player.x, player.y, player.width, player.height, player.pose().ordinal(),
                player.isFacingLeft(), player.onGround, player.isInvincible(), player.isStunned(),
                player.flashOn(frameIndex));
        StageSpec st = state.stage();
        // 幽灵回放：按当前帧号取上一局最佳记录的采样（没有记录或幽灵已跑完时为 null）
        FrameSnapshot.GhostView ghostView = null;
        if (ghost != null) {
            GhostTrace.Sample gs = ghost.at(frameIndex);
            if (gs != null) {
                ghostView = new FrameSnapshot.GhostView(gs.x(), gs.y(), gs.pose(), gs.facingLeft());
            }
        }
        snapshot = new FrameSnapshot(
                mode,
                st == null ? 0 : st.number(),
                st == null ? "" : st.name(),
                st == null ? null : st.goal(),
                st == null ? 0 : st.goalCount(),
                frameIndex,
                pv,
                List.copyOf(coins),
                List.copyOf(enemies),
                List.copyOf(balls),
                List.copyOf(particles),
                state.getScore(),
                state.getCoins(),
                state.getStomps(),
                state.getLives(),
                state.getRemainingMs(),
                state.getElapsedMs(),
                state.hasTargetReached(),
                state.getOutcome(),
                jumpPoked,
                landPoked,
                sceneSeed,
                shakeFrames,
                ghostView);
        // 录制本帧玩家位置：只在帧号真正前进时记一条，顿帧 / 结算重发不会插入重复帧
        if (frameIndex != lastRecordedFrame) {
            lastRecordedFrame = frameIndex;
            ghostRecorder.record(player.x, player.y, player.pose().ordinal(), player.isFacingLeft());
        }
    }

    // ===================== 只读访问 / 测试入口 =====================

    public GameMode mode() {
        return mode;
    }

    public StageSpec stage() {
        return stage;
    }

    public GameState state() {
        return state;
    }

    public Player player() {
        return player;
    }

    public InputState input() {
        return input;
    }

    public FrameSnapshot snapshot() {
        return snapshot;
    }

    /**
     * 设置本局要回放的幽灵轨迹（上一局最佳记录）；传 null 或空轨迹表示不回放。
     * 可在开局前调用，运行中调用也会从下一帧起生效（按帧号对齐）。
     */
    public void setGhost(GhostTrace trace) {
        this.ghost = trace == null || trace.isEmpty() ? null : trace;
        // 立即重发一次当前帧快照：开局前调用时，界面拿到的首帧快照就带着幽灵
        publish();
    }

    /** 本局录制到的位置轨迹（结算时若刷新纪录则交给界面层落盘）。 */
    public GhostTrace ghostTrace() {
        return ghostRecorder.toTrace();
    }

    public List<GameConfig.Platform> platforms() {
        return platforms;
    }

    public SpawnQuota quota() {
        return quota;
    }

    public long framesStepped() {
        return framesStepped;
    }

    public boolean isRunning() {
        return running;
    }

    /**
     * 测试 / 调试：模拟生成器把一只敌人放进队列（消耗配额，下一帧步 2 排空并进入预警）。
     */
    public void enqueueEnemy(Enemy e) {
        quota.take(e.kind);
        enemyQueue.add(e);
    }

    /** 测试 / 调试：把一枚金币放进生成队列。 */
    public void enqueueCoin(Coin c) {
        coinQueue.add(c);
    }

    /**
     * 测试 / 调试：立刻把一只已正式入场的敌人放入场上（跳过预警与队列），
     * 不消耗配额。仅用于单元测试摆放场景。
     */
    public void addEnemyNow(Enemy e) {
        e.setPlatforms(platforms);
        e.setSpeedScale(speedScale);
        e.spawned = true;
        e.warningFrames = 0;
        e.newThisFrame = false;
        e.bornAtMs = state.getLogicalMs();
        state.add(e);
    }

    /** 测试 / 调试：立刻把一枚金币放到场上。 */
    public void addCoinNow(Coin c) {
        state.add(c);
    }

    public EnemySpawner enemySpawner() {
        return enemySpawner;
    }

    public int spawnX() {
        return spawnX;
    }

    public int spawnY() {
        return spawnY;
    }
}
