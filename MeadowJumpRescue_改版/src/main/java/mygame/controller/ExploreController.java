package mygame.controller;

import java.util.ArrayList;
import java.util.BitSet;
import java.util.List;
import java.util.Random;
import java.util.concurrent.locks.LockSupport;
import mygame.model.Bat;
import mygame.model.Checkpoint;
import mygame.model.Coin;
import mygame.model.Enemy;
import mygame.model.EnemyKind;
import mygame.model.ExploreFog;
import mygame.model.ExploreLevel;
import mygame.model.GameConfig;
import mygame.model.GameState;
import mygame.model.Hedgehog;
import mygame.model.Platforms;
import mygame.model.Player;
import mygame.model.Slime;
import mygame.model.Turtle;

/**
 * 探索闯关控制器（独立模式，与 {@link GameController}、{@link CoopController} 互不依赖）：
 * 固定 1/60s 逻辑帧循环，驱动宽世界里的单人玩家。
 *
 * <p>与既有模式的差异只在三处：</p>
 * <ul>
 *   <li>世界宽度取 {@link ExploreLevel#worldWidth()}（可大于 800），玩家 / 敌人边界与渲染相机都以它为准；</li>
 *   <li>敌人按 {@link ExploreLevel.Section} 区段触发：玩家中心 x 第一次达到区段 {@code startX} 时
 *       按固定落点生成（带 0.6s 预警），离开后不补充；</li>
 *   <li>检查点碰触即激活为最近重生点；受伤扣 1 条命并从最近检查点重生（已拾取金币保留、
 *       已触发区段不回刷、计时不回退）。3 条命用尽判失败；碰到终点旗判过关。</li>
 * </ul>
 */
public class ExploreController {

    /** 初始生命数（爱心）。 */
    public static final int INITIAL_LIVES = 3;
    /** 相机死区：玩家屏幕位置在 [左 1/3, 右 1/3] 之间时相机不动。 */
    public static final int DEAD_ZONE_LEFT = GameConfig.WORLD_WIDTH / 3;
    public static final int DEAD_ZONE_RIGHT = GameConfig.WORLD_WIDTH * 2 / 3;
    /** 落地音效最小下落速度：与单人 / 双人模式一致，轻贴地面不触发落地音效。 */
    private static final double LAND_SOUND_MIN_FALL_SPEED = 4.0;

    private final ExploreLevel level;
    private final Player player;
    private final InputState input = new InputState();
    private final List<GameConfig.Platform> platforms;
    private final List<Coin> coins = new ArrayList<>();
    private final List<Enemy> enemies = new ArrayList<>();
    private final List<Checkpoint> checkpoints;
    private final boolean[] checkpointActive;
    private final boolean[] sectionTriggered;
    private final int totalCoins;
    /** 本局已探索格网位图（小地图迷雾）：只增不减，随快照发布给视图与存档。 */
    private final BitSet explored;

    private int activeCheckpoint = -1;
    private double checkpointActivatedAtMs = -1;
    private int respawnX;
    private int respawnY;
    private int camX;
    private int lives = INITIAL_LIVES;
    private int coinsCollected = 0;
    private int stomps = 0;
    private double elapsedMs = 0;
    private long frameIndex = 0;
    /** 踩踏顿帧剩余帧数：>0 时冻结逻辑若干帧（只递减震屏与顿帧）。 */
    private int hitstopFrames = 0;
    private int shakeFrames = 0;
    private boolean jumpPoked = false;
    private boolean landPoked = false;
    private GameState.Outcome outcome = GameState.Outcome.NONE;

    private volatile ExploreSnapshot snapshot;
    private volatile boolean running = false;
    private volatile Thread loopThread;

    /** 从关卡出生点开始（不继承检查点，迷雾从空开始）。 */
    public ExploreController(ExploreLevel level) {
        this(level, -1, null);
    }

    /** 从关卡出生点或指定检查点开始，迷雾从空开始。 */
    public ExploreController(ExploreLevel level, int startCheckpoint) {
        this(level, startCheckpoint, null);
    }

    /**
     * @param startCheckpoint 失败重试时从最近激活的检查点开始（下标，-1 表示从关卡出生点开始）。
     *                        该检查点及之前的检查点视为已激活，其左侧区段不再刷怪。
     * @param initialFog      已从存档恢复的探索位图（null 表示从空开始）；控制器取其副本后继续点亮。
     */
    public ExploreController(ExploreLevel level, int startCheckpoint, BitSet initialFog) {
        if (level == null) {
            throw new IllegalArgumentException("explore level must not be null");
        }
        this.level = level;
        this.platforms = level.platforms();
        this.checkpoints = level.checkpoints();
        this.checkpointActive = new boolean[checkpoints.size()];
        this.sectionTriggered = new boolean[level.sections().size()];
        this.totalCoins = level.coins().size();
        this.explored = new BitSet();
        if (initialFog != null) {
            this.explored.or(initialFog);
        }
        ExploreFog.trim(this.explored, level.worldWidth());
        for (ExploreLevel.CoinSpot c : level.coins()) {
            coins.add(new Coin(c.x(), c.y()));
        }

        int startCp = Math.max(-1, Math.min(checkpoints.size() - 1, startCheckpoint));
        int sx = level.spawnX();
        int sy = level.spawnY();
        if (startCp >= 0) {
            Checkpoint cp = checkpoints.get(startCp);
            sx = cp.x();
            sy = cp.y() + cp.height() - Player.HEIGHT;
            for (int i = 0; i <= startCp; i++) {
                checkpointActive[i] = true;
            }
            activeCheckpoint = startCp;
            for (int i = 0; i < sectionTriggered.length; i++) {
                if (level.sections().get(i).startX() < sx) {
                    sectionTriggered[i] = true;
                }
            }
        }
        this.respawnX = sx;
        this.respawnY = sy;
        this.player = new Player(sx, sy);
        this.player.vy = 0;
        this.player.onGround = sy + player.height >= GameConfig.GROUND_TOP
                || Platforms.supportedAt(player, platforms);
        this.camX = nextCamX(0, sx + player.width / 2, level.worldWidth());
        markFogVisible();
        publish();
    }

    // ===================== 生命周期 =====================

    /** 启动逻辑帧线程（守护线程）。 */
    public synchronized void start() {
        if (running) {
            return;
        }
        running = true;
        Thread t = new Thread(this::loop, "explore-loop");
        t.setDaemon(true);
        loopThread = t;
        t.start();
    }

    /** 停止逻辑帧线程（幂等；等待线程退出）。 */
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
                    if (outcome != GameState.Outcome.NONE) {
                        running = false;
                        break;
                    }
                }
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
        }
    }

    // ===================== 每帧 =====================

    /** 执行一帧（公开供测试与调试直接驱动）。 */
    public void stepFrame() {
        jumpPoked = false;
        landPoked = false;
        if (outcome != GameState.Outcome.NONE) {
            publish();
            return;
        }
        if (hitstopFrames > 0) {
            hitstopFrames--;
            tickShake();
            publish();
            return;
        }
        tickShake();
        // 步 1：读输入（清掉跳跃边沿）
        FrameInput in = input.snapshot();
        frameIndex++;
        elapsedMs += GameConfig.FRAME_MS;

        // 步 2：区段刷怪（进入区段即按固定落点生成，带预警）
        triggerSections();
        // 步 3：输入作用于玩家
        applyInput(in);
        // 步 4：全量更新玩家（重力 / 位移 / 姿态）
        player.update(1.0);
        boolean airborneBefore = !player.onGround;
        double fallSpeedBefore = player.vy;
        // 步 5：平台落地与夹回世界
        resolveLandingAndClamp();
        if (airborneBefore && player.onGround && fallSpeedBefore >= LAND_SOUND_MIN_FALL_SPEED) {
            landPoked = true;
        }
        // 步 6：敌人预警计时 + 更新 + 落地
        tickEnemies();
        // 步 7：交互（金币 → 检查点 → 敌人 / 踩踏 → 终点）
        interactions();
        // 步 8：玩家状态计时器
        if (player.stunFrames > 0) {
            player.stunFrames--;
        }
        if (player.invincibleFrames > 0) {
            player.invincibleFrames--;
        }
        // 步 9：相机死区跟随
        camX = nextCamX(camX, player.x + player.width / 2, level.worldWidth());
        // 步 9.5：小地图迷雾——点亮当前视野覆盖的格子与玩家所在格
        markFogVisible();
        // 步 10：发布只读快照
        publish();
    }

    /** 把当前视野覆盖的格子与玩家中心所在格并入已探索位图。 */
    private void markFogVisible() {
        ExploreFog.markVisible(explored, level.worldWidth(), camX,
                player.x + player.width / 2, player.y + player.height / 2);
    }

    private void tickShake() {
        if (shakeFrames > 0) {
            shakeFrames--;
        }
    }

    // ---------- 步 2：区段刷怪 ----------

    private void triggerSections() {
        int centerX = player.x + player.width / 2;
        List<ExploreLevel.Section> sections = level.sections();
        for (int i = 0; i < sections.size(); i++) {
            if (sectionTriggered[i]) {
                continue;
            }
            ExploreLevel.Section sec = sections.get(i);
            if (centerX >= sec.startX()) {
                sectionTriggered[i] = true;
                int spawnIndex = 0;
                for (ExploreLevel.EnemySpawn sp : sec.spawns()) {
                    enemies.add(createEnemy(sp, spawnIndex++));
                }
            }
        }
    }

    private Enemy createEnemy(ExploreLevel.EnemySpawn sp, int spawnIndex) {
        Random rnd = new Random(level.id() * 7919L + sp.x() * 31L + sp.y() * 17L + spawnIndex);
        Enemy e = switch (sp.kind()) {
            case BAT -> new Bat(sp.x(), sp.y(), sp.direction());
            case TURTLE -> new Turtle(sp.x(), sp.y(), sp.direction());
            case SLIME -> new Slime(sp.x(), sp.y(), rnd);
            case HEDGEHOG -> new Hedgehog(sp.x(), sp.y(), sp.direction());
        };
        e.setPlatforms(platforms);
        e.setWorldWidth(level.worldWidth());
        e.spawned = false;
        e.warningFrames = GameConfig.SPAWN_WARNING_FRAMES;
        e.newThisFrame = true;
        return e;
    }

    // ---------- 步 3：输入 ----------

    private void applyInput(FrameInput in) {
        if (player.isStunned()) {
            player.vx = 0;
            player.setMoveVelocity(0);
            return;
        }
        int dir = 0;
        if (in.left() && !in.right()) {
            dir = -1;
        } else if (in.right() && !in.left()) {
            dir = 1;
        }
        player.setSprinting(false);
        player.setMoveVelocity(dir * GameConfig.PLAYER_SPEED);
        if (in.jump()) {
            player.jumpBufferFrames = GameConfig.JUMP_BUFFER_FRAMES;
        }
        if (player.jumpBufferFrames > 0 && player.jump()) {
            jumpPoked = true;
        }
        if (in.down()) {
            boolean dropped = player.onGround
                    && player.dropThrough(Platforms.supportingPlatform(player, platforms));
            if (!dropped) {
                player.fastFall();
            }
        }
    }

    // ---------- 步 5：落地与夹回世界 ----------

    private void resolveLandingAndClamp() {
        Platforms.resolveVertical(player, platforms);
        clampPlayer();
    }

    private void clampPlayer() {
        if (player.x < 0) {
            player.x = 0;
        }
        int maxX = level.worldWidth() - player.width;
        if (player.x > maxX) {
            player.x = maxX;
        }
        if (player.y < 0) {
            player.y = 0;
            if (player.vy < 0) {
                player.vy = 0;
            }
        }
        if (player.y + player.height > GameConfig.GROUND_TOP) {
            player.y = GameConfig.GROUND_TOP - player.height;
            player.vy = 0;
            player.onGround = true;
        }
    }

    // ---------- 步 6：敌人 ----------

    private void tickEnemies() {
        for (Enemy e : enemies) {
            if (!e.alive) {
                continue;
            }
            if (e.newThisFrame) {
                // 本帧刚生成的预警：从下一帧起才递减
                e.newThisFrame = false;
            } else if (!e.spawned && e.warningFrames > 0) {
                e.warningFrames--;
                if (e.warningFrames == 0) {
                    if (player.intersects(e)) {
                        // 预警结束时落点与玩家相交：取消生成
                        e.alive = false;
                        continue;
                    }
                    e.spawned = true;
                }
            }
            e.update(1.0);
            if (e.usesGravity()) {
                Platforms.resolveVertical(e, platforms);
            }
            clampEnemy(e);
        }
        enemies.removeIf(e -> !e.alive);
    }

    private void clampEnemy(Enemy e) {
        if (e.x < 0) {
            e.x = 0;
        }
        int maxX = level.worldWidth() - e.width;
        if (e.x > maxX) {
            e.x = maxX;
        }
    }

    // ---------- 步 7：交互 ----------

    private void interactions() {
        // 1) 金币：先于敌人（无敌期间照常拾取）
        for (Coin c : coins) {
            if (c.alive && player.intersects(c)) {
                c.alive = false;
                coinsCollected++;
            }
        }
        // 2) 检查点：碰触即激活，只保留最近激活的一个作为重生点
        for (int i = 0; i < checkpoints.size(); i++) {
            if (checkpointActive[i]) {
                continue;
            }
            Checkpoint cp = checkpoints.get(i);
            if (overlaps(player, cp.x(), cp.y(), cp.width(), cp.height())) {
                checkpointActive[i] = true;
                activeCheckpoint = i;
                respawnX = cp.x();
                respawnY = cp.y() + cp.height() - player.height;
                checkpointActivatedAtMs = elapsedMs;
            }
        }
        // 3) 敌人：无敌时整段跳过
        if (!player.isInvincible()) {
            Enemy stompTarget = null;
            for (Enemy e : enemies) {
                if (isActiveEnemy(e) && player.intersects(e) && canStomp(e)) {
                    stompTarget = e;
                    break;
                }
            }
            if (stompTarget != null) {
                stompTarget.onStomp();
                stomps++;
                hitstopFrames = GameConfig.STOMP_HITSTOP_FRAMES;
                shakeFrames = GameConfig.SHAKE_FRAMES;
                player.vy = GameConfig.STOMP_BOUNCE;
                player.onGround = false;
            }
            for (Enemy e : enemies) {
                if (e == stompTarget) {
                    continue;
                }
                if (isActiveEnemy(e) && player.intersects(e)) {
                    hurtPlayer();
                    break;
                }
            }
        }
        // 4) 终点：碰到终点旗即过关
        if (outcome == GameState.Outcome.NONE
                && overlaps(player, level.goalX(), level.goalY(),
                        ExploreLevel.GOAL_WIDTH, ExploreLevel.GOAL_HEIGHT)) {
            outcome = GameState.Outcome.CLEARED;
        }
    }

    private boolean isActiveEnemy(Enemy e) {
        return e.alive && e.spawned && !e.isShell();
    }

    /** 踩踏四条件：下落中、上一帧脚底不高于敌人顶部、当前帧相交、敌人可踩。 */
    private boolean canStomp(Enemy e) {
        return player.vy > 0
                && player.prevY + player.height <= e.y
                && e.canBeStomped();
    }

    /** 受伤：扣 1 条命并从最近检查点重生（已拾取金币保留、已触发区段不回刷）。 */
    private void hurtPlayer() {
        shakeFrames = GameConfig.SHAKE_FRAMES;
        lives--;
        if (lives <= 0) {
            lives = 0;
            outcome = GameState.Outcome.FAILED;
            return;
        }
        player.respawnAt(respawnX, respawnY, level.worldWidth());
        player.beginInvincible(GameConfig.INVINCIBLE_FRAMES);
    }

    private static boolean overlaps(Player p, int x, int y, int w, int h) {
        return p.x < x + w && p.x + p.width > x && p.y < y + h && p.y + p.height > y;
    }

    // ===================== 相机 =====================

    /**
     * 相机死区跟随的纯函数：玩家中心在屏幕 [1/3, 2/3] 之间时相机不动，
     * 越过左 / 右边界才推动相机，最后夹在 {@code [0, worldWidth - 800]}。
     */
    public static int nextCamX(int camX, int playerCenterX, int worldWidth) {
        int max = Math.max(0, worldWidth - GameConfig.WORLD_WIDTH);
        int screenX = playerCenterX - camX;
        int next = camX;
        if (screenX < DEAD_ZONE_LEFT) {
            next = playerCenterX - DEAD_ZONE_LEFT;
        } else if (screenX > DEAD_ZONE_RIGHT) {
            next = playerCenterX - DEAD_ZONE_RIGHT;
        }
        if (next < 0) {
            next = 0;
        }
        if (next > max) {
            next = max;
        }
        return next;
    }

    // ===================== 发布快照 =====================

    private void publish() {
        List<FrameSnapshot.CoinView> coinViews = new ArrayList<>();
        for (Coin c : coins) {
            if (c.alive) {
                coinViews.add(new FrameSnapshot.CoinView(c.x, c.y));
            }
        }
        List<FrameSnapshot.EnemyView> enemyViews = new ArrayList<>();
        for (Enemy e : enemies) {
            if (e.alive) {
                enemyViews.add(new FrameSnapshot.EnemyView(e.kind, e.x, e.y, e.width, e.height,
                        e.getFrame(), e.spawned, e.isShell(), e.facingSign() < 0, e.warningFrames));
            }
        }
        List<ExploreSnapshot.CheckpointView> cpViews = new ArrayList<>();
        for (int i = 0; i < checkpoints.size(); i++) {
            Checkpoint cp = checkpoints.get(i);
            cpViews.add(new ExploreSnapshot.CheckpointView(cp.x(), cp.y(), cp.width(), cp.height(),
                    checkpointActive[i]));
        }
        FrameSnapshot.PlayerView pv = new FrameSnapshot.PlayerView(
                player.x, player.y, player.width, player.height, player.pose().ordinal(),
                player.isFacingLeft(), player.onGround, player.isInvincible(), player.isStunned(),
                player.flashOn(frameIndex));
        int worldWidth = level.worldWidth();
        int fogCols = ExploreFog.cols(worldWidth);
        int fogRows = ExploreFog.rows();
        ExploreSnapshot.FogView fogView = new ExploreSnapshot.FogView(
                fogCols, fogRows, explored,
                ExploreFog.count(explored, worldWidth), fogCols * fogRows,
                ExploreFog.percent(explored, worldWidth));
        snapshot = new ExploreSnapshot(
                level.id(),
                level.name(),
                camX,
                frameIndex,
                elapsedMs,
                lives,
                INITIAL_LIVES,
                pv,
                List.copyOf(coinViews),
                List.copyOf(enemyViews),
                List.copyOf(cpViews),
                level.goalX(),
                level.goalY(),
                coinsCollected,
                totalCoins,
                stomps,
                activeCheckpoint,
                checkpointActivatedAtMs,
                jumpPoked,
                landPoked,
                outcome,
                fogView,
                shakeFrames);
    }

    // ===================== 只读访问 / 测试入口 =====================

    public ExploreLevel level() {
        return level;
    }

    /** 玩家输入区。 */
    public InputState input() {
        return input;
    }

    /** 玩家模型对象（测试用；游戏界面只读快照）。 */
    public Player player() {
        return player;
    }

    /** 当前存活敌人（只读副本，测试 / 调试用）。 */
    public List<Enemy> enemies() {
        return List.copyOf(enemies);
    }

    /** 当前场上尚未拾取的金币（只读副本，测试 / 调试用）。 */
    public List<Coin> coins() {
        return List.copyOf(coins);
    }

    public ExploreSnapshot snapshot() {
        return snapshot;
    }

    public int lives() {
        return lives;
    }

    public int camX() {
        return camX;
    }

    /** 本局已探索位图的副本（测试 / 存档提交用）。 */
    public BitSet explored() {
        return (BitSet) explored.clone();
    }

    public int activeCheckpoint() {
        return activeCheckpoint;
    }

    public int respawnX() {
        return respawnX;
    }

    public int respawnY() {
        return respawnY;
    }

    public int coinsCollected() {
        return coinsCollected;
    }

    public int stomps() {
        return stomps;
    }

    public double elapsedMs() {
        return elapsedMs;
    }

    public GameState.Outcome outcome() {
        return outcome;
    }

    public boolean isRunning() {
        return running;
    }

    public long framesStepped() {
        return frameIndex;
    }
}
