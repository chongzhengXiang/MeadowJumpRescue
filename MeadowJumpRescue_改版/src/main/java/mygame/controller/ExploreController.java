package mygame.controller;

import java.util.ArrayList;
import java.util.BitSet;
import java.util.HashSet;
import java.util.List;
import java.util.Random;
import java.util.Set;
import java.util.concurrent.locks.LockSupport;
import mygame.model.Arrow;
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
import mygame.model.HitFx;
import mygame.model.Platforms;
import mygame.model.Player;
import mygame.model.Slime;
import mygame.model.Turtle;
import mygame.model.Weapon;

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
    /** A2：攻击输入缓冲窗口（帧）。攻击中按 J 会被记住，收招结束当帧若仍有效则自动接下一刀。 */
    public static final int ATTACK_BUFFER_FRAMES = 8;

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
    /** 本局已探索格网位图（小地图迷雾）：按房间块整块点亮，只增不减，随快照发布给视图与存档。 */
    private final BitSet explored;
    /** 本局最近一次新点亮房间的下标与时刻（驱动 0.8s 闪边）；-1 表示尚未有新点亮（构造期点亮不计）。 */
    private int revealedRoom = -1;
    private double roomRevealedAtMs = -1;
    /** 支线晶石是否已拾取（下标对应 level.pearls()）。 */
    private final boolean[] pearlTaken;
    private final int totalPearls;
    /** 钥匙是否已拾取、对应闸门是否已开启（下标一一对应 level.keys() / level.gates()）。 */
    private final boolean[] keyTaken;
    private final boolean[] gateOpen;

    /** 可破坏藤蔓墙（C2）：剩余 hp、是否已破（下标对应 level.walls()）。 */
    private final int[] wallHp;
    private final boolean[] wallBroken;
    /** 本局已破开墙数（含从检查点重开时默认已破的墙）与累计命中次数（含击破那一下）。 */
    private int wallsBroken = 0;
    private int wallHits = 0;
    /** 本次挥击已命中过的墙下标（同一次攻击每面墙只扣 1 hp）。 */
    private final Set<Integer> wallsHitThisSwing = new HashSet<>();
    /** 最近一次撞上未破墙 / 命中墙 / 破开墙的逻辑时刻（毫秒）；-1 表示尚未发生。 */
    private double wallBlockedAtMs = -1;
    private double wallHitAtMs = -1;
    private double wallBrokenAtMs = -1;

    /**
     * 踩板限时藤门（C3）：下标与 level.plates() / timedGates() 一一对应。
     * platePressed 记录本帧玩家是否踩住板；timedGateOpenUntilMs 是棘门保持开启到的逻辑时刻（0 = 从未开启）。
     */
    private final boolean[] platePressed;
    private final double[] timedGateOpenUntilMs;
    /** 最近一次踩上压力板（上升沿）/ 撞上关闭棘门的逻辑时刻（毫秒）；-1 表示尚未发生。 */
    private double platePressedAtMs = -1;
    private double timedGateBlockedAtMs = -1;

    /** 本局带入的武器（D 阶段：默认短刃；入口页选择后从构造传入）。 */
    private final Weapon weapon;
    /** 当前攻击帧：-1 表示空闲；0 起按「前摇 → 命中 → 收招」推进，播完回到 -1。 */
    private int attackFrame = -1;
    /** 起手瞬间锁定的朝向（攻击期间不随输入改变，也不随 vx=0 丢失）。 */
    private boolean attackFacingLeft = false;
    /** 本次挥砍 / 突刺已命中过的敌人（同一次攻击每个敌人只结算一次）。 */
    private final Set<Enemy> hitThisSwing = new HashSet<>();
    /** 本帧被武器命中的敌人（同帧接触伤害跳过它们，避免打死了还掉血）。 */
    private final Set<Enemy> weaponHitThisFrame = new HashSet<>();
    /** 飞行中的箭矢（只在控制器内存在，不入存档）。 */
    private final List<Arrow> arrows = new ArrayList<>();
    /** 命中星爆特效（12 帧后过期）。 */
    private final List<HitFx> hitFx = new ArrayList<>();
    /** 箭袋剩余箭数（近战武器恒为 0；仅短弓有容量 12）。 */
    private int ammo;
    /** 武器击杀 / 击破计数（盾龟缩壳也计入；随快照发布驱动命中音效，后续 C 阶段评价使用）。 */
    private int weaponKills = 0;
    /** 攻击输入缓冲剩余帧数（A2）：攻击中按 J 会缓存，收招结束当帧若缓冲仍有效则自动接下一次攻击。 */
    private int attackBufferFrames = 0;
    /** 本帧按 J 但箭袋为空被拒的瞬间标记（只存活 1 帧，随快照发布供界面播放提示音）。 */
    private boolean attackDenied = false;

    private int activeCheckpoint = -1;
    private double checkpointActivatedAtMs = -1;
    private int respawnX;
    private int respawnY;
    private int camX;
    private int lives = INITIAL_LIVES;
    private int coinsCollected = 0;
    private int pearlsCollected = 0;
    private int stomps = 0;
    private double elapsedMs = 0;
    private double keyTakenAtMs = -1;
    private double gateBlockedAtMs = -1;
    private long frameIndex = 0;
    /** 临时暂停（打开全屏地图时由界面层打开）：冻结逻辑与计时，仍持续发布快照。 */
    private volatile boolean paused = false;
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
        this(level, -1, null, Weapon.SWORD);
    }

    /** 从关卡出生点或指定检查点开始，迷雾从空开始。 */
    public ExploreController(ExploreLevel level, int startCheckpoint) {
        this(level, startCheckpoint, null, Weapon.SWORD);
    }

    /** 带存档迷雾的旧构造（武器默认短刃）。 */
    public ExploreController(ExploreLevel level, int startCheckpoint, BitSet initialFog) {
        this(level, startCheckpoint, initialFog, Weapon.SWORD);
    }

    /**
     * @param startCheckpoint 失败重试时从最近激活的检查点开始（下标，-1 表示从关卡出生点开始）。
     *                        该检查点及之前的检查点视为已激活，其左侧区段不再刷怪。
     * @param initialFog      已从存档恢复的探索位图（null 表示从空开始）；控制器取其副本、裁剪越界位，
     *                        先用 {@link ExploreFog#snapToRooms} 把旧档里沾到格的房间补满整块，
     *                        再点亮出生点（或检查点）所在房间；构造期点亮不触发闪边。
     * @param weapon          本局带入的武器（null 回落到短刃）。
     */
    public ExploreController(ExploreLevel level, int startCheckpoint, BitSet initialFog, Weapon weapon) {
        if (level == null) {
            throw new IllegalArgumentException("explore level must not be null");
        }
        this.level = level;
        this.weapon = weapon == null ? Weapon.SWORD : weapon;
        this.ammo = this.weapon.quiverSize();
        this.platforms = level.platforms();
        this.checkpoints = level.checkpoints();
        this.checkpointActive = new boolean[checkpoints.size()];
        this.sectionTriggered = new boolean[level.sections().size()];
        this.totalCoins = level.coins().size();
        this.pearlTaken = new boolean[level.pearls().size()];
        this.totalPearls = level.pearls().size();
        this.keyTaken = new boolean[level.keys().size()];
        this.gateOpen = new boolean[level.gates().size()];
        this.wallHp = new int[level.walls().size()];
        this.wallBroken = new boolean[level.walls().size()];
        for (int i = 0; i < wallHp.length; i++) {
            wallHp[i] = level.walls().get(i).hp();
        }
        this.platePressed = new boolean[level.plates().size()];
        this.timedGateOpenUntilMs = new double[level.timedGates().size()];
        this.explored = new BitSet();
        if (initialFog != null) {
            this.explored.or(initialFog);
        }
        ExploreFog.trim(this.explored, level.worldWidth());
        ExploreFog.snapToRooms(this.explored, level.worldWidth(), level.rooms());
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
            // 从检查点重开：整道闸门都在出生点左侧时视为已开启，避免回头找钥匙
            for (int i = 0; i < gateOpen.length; i++) {
                ExploreLevel.KeyGate gt = level.gates().get(i);
                if (gt.x() + gt.width() <= sx) {
                    keyTaken[i] = true;
                    gateOpen[i] = true;
                }
            }
            // 从检查点重开：整面藤蔓墙都在出生点左侧时视为已破开，避免回头被墙挡住
            for (int i = 0; i < wallBroken.length; i++) {
                ExploreLevel.BreakWall w = level.walls().get(i);
                if (w.x() + w.width() <= sx) {
                    wallBroken[i] = true;
                    wallsBroken++;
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
        // 构造期点亮出生点 / 检查点所在房间：不记录新点亮事件（不触发闪边）
        ExploreFog.markRoomAt(explored, level.worldWidth(), level.rooms(), player.x + player.width / 2);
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
        attackDenied = false;
        if (outcome != GameState.Outcome.NONE) {
            publish();
            return;
        }
        if (paused) {
            // 打开全屏地图期间冻结逻辑与计时，但持续发布快照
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
        // 步 1：读输入（清掉跳跃边沿与攻击按下沿）
        FrameInput in = input.snapshot();
        boolean attackEdge = input.takeAttack();
        frameIndex++;
        elapsedMs += GameConfig.FRAME_MS;

        // 步 2：区段刷怪（进入区段即按固定落点生成，带预警）
        triggerSections();
        // 步 3：输入作用于玩家（含武器攻击状态机）
        applyInput(in, attackEdge);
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
        // 步 7：交互（金币 → 检查点 → 武器命中 / 箭矢 → 敌人 / 踩踏 → 终点）
        interactions();
        // 步 8：玩家状态计时器（攻击帧推进与特效老化在发布快照之后进行，保证快照显示的是本帧实际执行的帧）
        if (player.stunFrames > 0) {
            player.stunFrames--;
        }
        if (player.invincibleFrames > 0) {
            player.invincibleFrames--;
        }
        // 步 9：相机死区跟随
        camX = nextCamX(camX, player.x + player.width / 2, level.worldWidth());
        // 步 9.5：小地图迷雾——走进房间块即整块点亮
        markFogRoom();
        // 步 10：发布只读快照（此时 attackFrame / hitFx 仍是本帧已结算的状态）
        publish();
        // 步 11：推进到下一帧（顿帧早退分支不会走到这里，所以冻结期间攻击帧与特效都静止）
        advanceAttack();
        tickHitFx();
    }

    /** 玩家中心所在房间整块点亮；新点亮时记录房间下标与时刻（驱动 0.8s 闪边）。 */
    private void markFogRoom() {
        int revealed = ExploreFog.markRoomAt(explored, level.worldWidth(), level.rooms(),
                player.x + player.width / 2);
        if (revealed >= 0) {
            revealedRoom = revealed;
            roomRevealedAtMs = elapsedMs;
        }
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

    private void applyInput(FrameInput in, boolean attackEdge) {
        if (player.isStunned()) {
            cancelAttack();
            player.vx = 0;
            player.setMoveVelocity(0);
            return;
        }
        // 攻击输入缓冲（A2）：任何时刻按下 J 都先记 8 帧，不因正在攻击而丢弃
        if (attackEdge) {
            attackBufferFrames = ATTACK_BUFFER_FRAMES;
            if (weapon.isRanged() && ammo <= 0) {
                attackDenied = true;
            }
        }
        // 空闲 + 缓冲仍有效 + 可攻击（空箭袋不进入攻击，避免把自己锁在原地）：起手
        if (attackFrame < 0 && attackBufferFrames > 0 && !(weapon.isRanged() && ammo <= 0)) {
            attackFrame = 0;
            attackFacingLeft = player.isFacingLeft();
            hitThisSwing.clear();
            wallsHitThisSwing.clear();
            attackBufferFrames = 0;
        }
        if (attackFrame >= 0) {
            // 攻击中：锁朝向、覆盖移动速度、忽略跳跃 / 下穿输入
            if (attackFrame == weapon.startup()) {
                // 命中帧首帧：近战前冲 / 短弓出箭
                applyLunge();
                if (weapon.isRanged()) {
                    fireArrow();
                }
            }
            player.setSprinting(false);
            player.setMoveVelocity(weapon.attackVelocity(attackFacingLeft));
            if (attackBufferFrames > 0) {
                attackBufferFrames--;
            }
            return;
        }
        if (attackBufferFrames > 0) {
            // 空闲但缓冲未能兑现（空箭袋）：随时间衰减
            attackBufferFrames--;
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

    /** 命中帧首帧前冲：按锁定朝向平移 {@link Weapon#lungePixels()} 像素并夹在世界内。 */
    private void applyLunge() {
        int lunge = weapon.lungePixels();
        if (lunge <= 0) {
            return;
        }
        int dx = attackFacingLeft ? -lunge : lunge;
        int maxX = level.worldWidth() - player.width;
        player.x = Math.max(0, Math.min(maxX, player.x + dx));
    }

    /** 短弓出箭：在命中帧首帧生成箭矢（耗 1 支箭），起点按朝右 x+34 / 朝左 x-18。 */
    private void fireArrow() {
        if (ammo <= 0) {
            return;
        }
        ammo--;
        int ax = attackFacingLeft ? player.x - 18 : player.x + 34;
        int maxX = level.worldWidth() - Arrow.WIDTH;
        ax = Math.max(0, Math.min(maxX, ax));
        int ay = Math.max(0, Math.min(GameConfig.GROUND_TOP - Arrow.HEIGHT,
                player.y + Weapon.ARROW_OFFSET_Y));
        arrows.add(new Arrow(ax, ay, attackFacingLeft, weapon.arrowRange()));
    }

    /** 收招结束 / 受伤 / 眩晕时取消当前攻击并清掉输入缓冲（在飞的箭矢由调用方决定是否清掉）。 */
    private void cancelAttack() {
        attackFrame = -1;
        attackBufferFrames = 0;
        hitThisSwing.clear();
        wallsHitThisSwing.clear();
    }

    /** 步 8：攻击帧推进；播完 {@link Weapon#totalFrames()} 帧后回到空闲（顿帧期间不调用）。 */
    private void advanceAttack() {
        if (attackFrame < 0) {
            return;
        }
        attackFrame++;
        if (attackFrame >= weapon.totalFrames()) {
            attackFrame = -1;
            hitThisSwing.clear();
            wallsHitThisSwing.clear();
        }
    }

    /** 步 8：命中特效老化，超过 {@link HitFx#MAX_AGE_FRAMES} 帧的移除。 */
    private void tickHitFx() {
        for (HitFx fx : hitFx) {
            fx.tick();
        }
        hitFx.removeIf(HitFx::expired);
    }

    // ---------- 步 5：落地与夹回世界 ----------

    private void resolveLandingAndClamp() {
        Platforms.resolveVertical(player, platforms);
        clampPlayer();
        applyGates();
        applyWalls();
        updatePressurePlates();
        applyTimedGates();
    }

    /**
     * 未持钥匙的藤蔓闸门横向阻挡玩家：相交时把玩家推到靠近的一侧，
     * 并记录最近一次碰壁时刻（HUD 用它在 1.6s 内提示「闸门紧闭」）。
     */
    private void applyGates() {
        List<ExploreLevel.KeyGate> gates = level.gates();
        for (int i = 0; i < gates.size(); i++) {
            if (gateOpen[i]) {
                continue;
            }
            ExploreLevel.KeyGate gt = gates.get(i);
            if (!overlaps(player, gt.x(), gt.y(), gt.width(), gt.height())) {
                continue;
            }
            if (player.x + player.width / 2 < gt.x() + gt.width() / 2) {
                player.x = gt.x() - player.width;
            } else {
                player.x = gt.x() + gt.width();
            }
            gateBlockedAtMs = elapsedMs;
        }
    }

    /**
     * C2：未破坏的可破坏藤蔓墙横向阻挡玩家（与闸门同推法），并记录最近一次撞墙时刻
     * （HUD 用它在 1.6s 内提示「藤蔓墙挡路 —— 按 J 攻击破开」）。
     */
    private void applyWalls() {
        List<ExploreLevel.BreakWall> walls = level.walls();
        for (int i = 0; i < walls.size(); i++) {
            if (wallBroken[i]) {
                continue;
            }
            ExploreLevel.BreakWall w = walls.get(i);
            if (!overlaps(player, w.x(), w.y(), w.width(), w.height())) {
                continue;
            }
            if (player.x + player.width / 2 < w.x() + w.width() / 2) {
                player.x = w.x() - player.width;
            } else {
                player.x = w.x() + w.width();
            }
            wallBlockedAtMs = elapsedMs;
        }
    }

    /**
     * C3：压力板检测。踩住某块板时把对应棘门的开启截止时刻刷新为 {@code elapsedMs + openMs}
     * （持续站着就一直开、离开后保留剩余时间）；上升沿记录 {@code platePressedAtMs} 供提示 / 音效。
     */
    private void updatePressurePlates() {
        List<ExploreLevel.PressurePlate> plates = level.plates();
        List<ExploreLevel.TimedGate> gates = level.timedGates();
        for (int i = 0; i < plates.size(); i++) {
            ExploreLevel.PressurePlate p = plates.get(i);
            boolean over = overlaps(player, p.x(), p.y(), p.width(), p.height());
            if (over) {
                if (!platePressed[i]) {
                    platePressedAtMs = elapsedMs;
                }
                if (i < gates.size()) {
                    timedGateOpenUntilMs[i] = elapsedMs + gates.get(i).openMs();
                }
            }
            platePressed[i] = over;
        }
    }

    /**
     * C3：未开启的限时藤门横向阻挡玩家（与闸门 / 藤墙同推法），并记录最近一次撞门时刻
     * （HUD 用它在 1.6s 内提示「棘门紧闭 —— 踩上压力板开门」）；关闭瞬间若玩家卡在门里按较近一侧推出。
     */
    private void applyTimedGates() {
        List<ExploreLevel.TimedGate> gates = level.timedGates();
        for (int i = 0; i < gates.size(); i++) {
            if (isTimedGateOpen(i)) {
                continue;
            }
            ExploreLevel.TimedGate gt = gates.get(i);
            if (!overlaps(player, gt.x(), gt.y(), gt.width(), gt.height())) {
                continue;
            }
            if (player.x + player.width / 2 < gt.x() + gt.width() / 2) {
                player.x = gt.x() - player.width;
            } else {
                player.x = gt.x() + gt.width();
            }
            timedGateBlockedAtMs = elapsedMs;
        }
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
        weaponHitThisFrame.clear();
        // 1) 金币：先于敌人（无敌期间照常拾取）
        for (Coin c : coins) {
            if (c.alive && player.intersects(c)) {
                c.alive = false;
                coinsCollected++;
            }
        }
        // 1.5) 支线晶石：碰到即拾取，仅计一次
        List<ExploreLevel.CoinSpot> pearlSpots = level.pearls();
        for (int i = 0; i < pearlSpots.size(); i++) {
            if (pearlTaken[i]) {
                continue;
            }
            ExploreLevel.CoinSpot ps = pearlSpots.get(i);
            if (overlaps(player, ps.x(), ps.y(), ExploreLevel.PEARL_SIZE, ExploreLevel.PEARL_SIZE)) {
                pearlTaken[i] = true;
                pearlsCollected++;
            }
        }
        // 1.6) 钥匙：拾取即打开对应藤蔓闸门
        List<ExploreLevel.KeySpot> keySpots = level.keys();
        for (int i = 0; i < keySpots.size(); i++) {
            if (keyTaken[i]) {
                continue;
            }
            ExploreLevel.KeySpot ks = keySpots.get(i);
            if (overlaps(player, ks.x(), ks.y(), ExploreLevel.KEY_WIDTH, ExploreLevel.KEY_HEIGHT)) {
                keyTaken[i] = true;
                if (i < gateOpen.length) {
                    gateOpen[i] = true;
                }
                keyTakenAtMs = elapsedMs;
            }
        }
        // 2) 检查点：首次碰触激活并补满箭袋；已激活的检查点允许短弓反复触碰补箭
        //    （C2：短弓在藤蔓墙前射空后可退回检查点补满，避免卡关；不重复弹「已激活」提示）
        for (int i = 0; i < checkpoints.size(); i++) {
            Checkpoint cp = checkpoints.get(i);
            if (!overlaps(player, cp.x(), cp.y(), cp.width(), cp.height())) {
                continue;
            }
            if (checkpointActive[i]) {
                if (weapon.isRanged() && ammo < weapon.quiverSize()) {
                    refillQuiver();
                }
                continue;
            }
            checkpointActive[i] = true;
            activeCheckpoint = i;
            respawnX = cp.x();
            respawnY = cp.y() + cp.height() - player.height;
            checkpointActivatedAtMs = elapsedMs;
            refillQuiver();
        }
        // 2.5) 近战武器命中判定（命中帧内，同一刀 / 同一枪每个敌人只结算一次）
        resolveMeleeHits();
        // 2.6) 箭矢移动与命中（先平移，再判平台 / 边界，再命中第一个已入场敌人）
        updateArrows();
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
                if (e == stompTarget || weaponHitThisFrame.contains(e)) {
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

    /** 近战命中帧：对命中框内尚未被本次攻击命中过的已入场敌人逐个 onHit（长枪可贯穿多个）。 */
    private void resolveMeleeHits() {
        if (!weapon.isMelee() || attackFrame < 0) {
            return;
        }
        Weapon.HitBox hb = weapon.hitbox(player.x, player.y, attackFacingLeft, attackFrame);
        if (hb == null) {
            return;
        }
        boolean any = false;
        for (Enemy e : enemies) {
            if (!isActiveEnemy(e) || hitThisSwing.contains(e)) {
                continue;
            }
            if (!rectsOverlap(hb.x(), hb.y(), hb.width(), hb.height(), e.x, e.y, e.width, e.height)) {
                continue;
            }
            hitThisSwing.add(e);
            applyWeaponHit(e, attackFacingLeft);
            any = true;
        }
        // C2：命中未破坏的藤蔓墙（同一次挥击每面墙只扣 1 hp；长枪可隔墙远打）
        List<ExploreLevel.BreakWall> walls = level.walls();
        for (int i = 0; i < walls.size(); i++) {
            if (wallBroken[i] || wallsHitThisSwing.contains(i)) {
                continue;
            }
            ExploreLevel.BreakWall w = walls.get(i);
            if (!rectsOverlap(hb.x(), hb.y(), hb.width(), hb.height(), w.x(), w.y(), w.width(), w.height())) {
                continue;
            }
            wallsHitThisSwing.add(i);
            int ix0 = Math.max(hb.x(), w.x());
            int ix1 = Math.min(hb.x() + hb.width(), w.x() + w.width());
            int iy0 = Math.max(hb.y(), w.y());
            int iy1 = Math.min(hb.y() + hb.height(), w.y() + w.height());
            damageWall(i, attackFacingLeft, (ix0 + ix1) / 2, (iy0 + iy1) / 2);
            any = true;
        }
        if (any) {
            hitstopFrames = Weapon.MELEE_HITSTOP_FRAMES;
            shakeFrames = GameConfig.SHAKE_FRAMES;
        }
    }

    /**
     * C2：命中藤蔓墙一次——扣 1 hp、在命中点生成 32×32 星爆，并记录命中时刻；
     * hp 归零则整面墙破开（本局不再恢复、不再阻挡），并记录破墙时刻。
     */
    private void damageWall(int index, boolean facingLeft, int hitX, int hitY) {
        if (wallBroken[index]) {
            return;
        }
        wallHits++;
        wallHitAtMs = elapsedMs;
        wallHp[index]--;
        hitFx.add(new HitFx(hitX - 16, hitY - 16, 32, 32, facingLeft));
        if (wallHp[index] <= 0) {
            wallBroken[index] = true;
            wallsBroken++;
            wallBrokenAtMs = elapsedMs;
        }
    }

    /** 箭矢推进：±9px 平移 → 平台 / 地面 / 世界边界消失 → 命中第一个已入场敌人后消失。 */
    private void updateArrows() {
        if (arrows.isEmpty()) {
            return;
        }
        int worldW = level.worldWidth();
        for (Arrow a : arrows) {
            if (!a.alive) {
                continue;
            }
            a.update();
            if (!a.alive) {
                continue;
            }
            if (a.x < 0 || a.x + Arrow.WIDTH > worldW
                    || a.y < 0 || a.y + Arrow.HEIGHT > GameConfig.GROUND_TOP) {
                a.alive = false;
                continue;
            }
            boolean blocked = false;
            for (GameConfig.Platform p : platforms) {
                if (rectsOverlap(a.x, a.y, Arrow.WIDTH, Arrow.HEIGHT, p.x(), p.y(), p.width(), p.height())) {
                    blocked = true;
                    break;
                }
            }
            if (blocked) {
                a.alive = false;
                continue;
            }
            // C2：箭先撞藤蔓墙（扣 1 hp、箭消失），再判敌人
            boolean hitWall = false;
            List<ExploreLevel.BreakWall> walls = level.walls();
            for (int i = 0; i < walls.size(); i++) {
                if (wallBroken[i]) {
                    continue;
                }
                ExploreLevel.BreakWall w = walls.get(i);
                if (rectsOverlap(a.x, a.y, Arrow.WIDTH, Arrow.HEIGHT, w.x(), w.y(), w.width(), w.height())) {
                    a.alive = false;
                    damageWall(i, a.facingLeft, a.x + Arrow.WIDTH / 2, a.y + Arrow.HEIGHT / 2);
                    hitstopFrames = Weapon.ARROW_HITSTOP_FRAMES;
                    shakeFrames = GameConfig.SHAKE_FRAMES;
                    hitWall = true;
                    break;
                }
            }
            if (hitWall) {
                continue;
            }
            for (Enemy e : enemies) {
                if (isActiveEnemy(e)
                        && rectsOverlap(a.x, a.y - Arrow.HIT_MARGIN_Y, Arrow.WIDTH,
                                Arrow.HEIGHT + 2 * Arrow.HIT_MARGIN_Y, e.x, e.y, e.width, e.height)) {
                    a.alive = false;
                    applyWeaponHit(e, a.facingLeft);
                    hitstopFrames = Weapon.ARROW_HITSTOP_FRAMES;
                    shakeFrames = GameConfig.SHAKE_FRAMES;
                    break;
                }
            }
        }
        arrows.removeIf(a -> !a.alive);
    }

    /** 武器命中结算：敌人 onHit（乌龟缩壳、其余死亡）+ 星爆特效 + 武器击杀计数。 */
    private void applyWeaponHit(Enemy e, boolean facingLeft) {
        HitFx fx = new HitFx(e.x, e.y, e.width, e.height, facingLeft);
        e.onHit();
        weaponKills++;
        hitFx.add(fx);
        weaponHitThisFrame.add(e);
    }

    /** 箭袋补满（激活检查点 / 受伤重生时；近战武器容量 0 不受影响）。 */
    private void refillQuiver() {
        ammo = weapon.quiverSize();
    }

    private static boolean rectsOverlap(int ax, int ay, int aw, int ah,
                                        int bx, int by, int bw, int bh) {
        return ax < bx + bw && ax + aw > bx && ay < by + bh && ay + ah > by;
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

    /**
     * 受伤：扣 1 条命并从最近检查点重生；取消当前攻击、清掉在飞箭矢并补满箭袋
     * （已拾取金币保留、已触发区段不回刷）。
     */
    private void hurtPlayer() {
        shakeFrames = GameConfig.SHAKE_FRAMES;
        cancelAttack();
        arrows.clear();
        refillQuiver();
        for (int i = 0; i < platePressed.length; i++) {
            platePressed[i] = false;
        }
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
        List<ExploreSnapshot.PearlView> pearlViews = new ArrayList<>();
        for (int i = 0; i < pearlTaken.length; i++) {
            ExploreLevel.CoinSpot ps = level.pearls().get(i);
            pearlViews.add(new ExploreSnapshot.PearlView(ps.x(), ps.y(), pearlTaken[i]));
        }
        List<ExploreSnapshot.KeyView> keyViews = new ArrayList<>();
        for (int i = 0; i < keyTaken.length; i++) {
            ExploreLevel.KeySpot ks = level.keys().get(i);
            keyViews.add(new ExploreSnapshot.KeyView(ks.x(), ks.y(), keyTaken[i]));
        }
        List<ExploreSnapshot.GateView> gateViews = new ArrayList<>();
        for (int i = 0; i < gateOpen.length; i++) {
            ExploreLevel.KeyGate gt = level.gates().get(i);
            gateViews.add(new ExploreSnapshot.GateView(gt.x(), gt.y(), gt.width(), gt.height(), !gateOpen[i]));
        }
        ExploreSnapshot.WeaponView weaponView = new ExploreSnapshot.WeaponView(
                weapon, attackFrame, ammo, weapon.quiverSize());
        List<ExploreSnapshot.ArrowView> arrowViews = new ArrayList<>();
        for (Arrow a : arrows) {
            if (a.alive) {
                arrowViews.add(new ExploreSnapshot.ArrowView(a.x, a.y, a.facingLeft));
            }
        }
        List<ExploreSnapshot.HitFxView> fxViews = new ArrayList<>();
        for (HitFx fx : hitFx) {
            fxViews.add(new ExploreSnapshot.HitFxView(fx.x, fx.y, fx.width, fx.height,
                    fx.ageFrames, HitFx.MAX_AGE_FRAMES, fx.facingLeft));
        }
        List<ExploreSnapshot.WallView> wallViews = new ArrayList<>();
        for (int i = 0; i < wallBroken.length; i++) {
            if (wallBroken[i]) {
                continue;
            }
            ExploreLevel.BreakWall w = level.walls().get(i);
            wallViews.add(new ExploreSnapshot.WallView(w.x(), w.y(), w.width(), w.height(),
                    wallHp[i], w.hp()));
        }
        List<ExploreSnapshot.PlateView> plateViews = new ArrayList<>();
        for (int i = 0; i < platePressed.length; i++) {
            ExploreLevel.PressurePlate pl = level.plates().get(i);
            plateViews.add(new ExploreSnapshot.PlateView(pl.x(), pl.y(), pl.width(), pl.height(),
                    platePressed[i]));
        }
        List<ExploreSnapshot.TimedGateView> timedGateViews = new ArrayList<>();
        for (int i = 0; i < timedGateOpenUntilMs.length; i++) {
            ExploreLevel.TimedGate tg = level.timedGates().get(i);
            boolean open = isTimedGateOpen(i);
            double remainMs = open ? Math.max(0.0, timedGateOpenUntilMs[i] - elapsedMs) : 0.0;
            timedGateViews.add(new ExploreSnapshot.TimedGateView(tg.x(), tg.y(), tg.width(), tg.height(),
                    open, remainMs, tg.openMs()));
        }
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
                shakeFrames,
                List.copyOf(pearlViews),
                pearlsCollected,
                totalPearls,
                List.copyOf(keyViews),
                List.copyOf(gateViews),
                keyTakenAtMs,
                gateBlockedAtMs,
                revealedRoom,
                roomRevealedAtMs,
                weaponView,
                List.copyOf(arrowViews),
                List.copyOf(fxViews),
                weaponKills,
                attackDenied,
                List.copyOf(wallViews),
                wallsBroken,
                wallBroken.length,
                wallHits,
                wallBlockedAtMs,
                wallHitAtMs,
                wallBrokenAtMs,
                List.copyOf(plateViews),
                List.copyOf(timedGateViews),
                platePressedAtMs,
                timedGateBlockedAtMs);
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

    /** 本局已拾取的支线晶石数。 */
    public int pearlsCollected() {
        return pearlsCollected;
    }

    /** 下标 {@code index} 的钥匙是否已拾取（越界返回 false）。 */
    public boolean isKeyTaken(int index) {
        return index >= 0 && index < keyTaken.length && keyTaken[index];
    }

    /** 下标 {@code index} 的闸门是否已开启（越界返回 false）。 */
    public boolean isGateOpen(int index) {
        return index >= 0 && index < gateOpen.length && gateOpen[index];
    }

    /** 下标 {@code index} 的藤蔓墙是否已破开（越界返回 false）。 */
    public boolean isWallBroken(int index) {
        return index >= 0 && index < wallBroken.length && wallBroken[index];
    }

    /** 下标 {@code index} 的藤蔓墙剩余 hp（越界或已破返回 0）。 */
    public int wallHp(int index) {
        return index >= 0 && index < wallHp.length && !wallBroken[index] ? wallHp[index] : 0;
    }

    /** 本局已破开的藤蔓墙数（含从检查点重开时默认已破的墙）。 */
    public int wallsBroken() {
        return wallsBroken;
    }

    /** 本局累计命中藤蔓墙次数（含击破那一下）。 */
    public int wallHits() {
        return wallHits;
    }

    /** 下标 {@code index} 的限时藤门当前是否开启（越界返回 false；1e-9 容差吸收浮点累计误差）。 */
    public boolean isTimedGateOpen(int index) {
        return index >= 0 && index < timedGateOpenUntilMs.length
                && elapsedMs < timedGateOpenUntilMs[index] - 1e-9;
    }

    /** 当前开启中的限时藤门座数。 */
    public int timedGatesOpen() {
        int count = 0;
        for (int i = 0; i < timedGateOpenUntilMs.length; i++) {
            if (isTimedGateOpen(i)) {
                count++;
            }
        }
        return count;
    }

    /** 下标 {@code index} 的限时藤门剩余开启毫秒（关闭 / 越界返回 0）。 */
    public double timedGateRemainMs(int index) {
        if (!isTimedGateOpen(index)) {
            return 0.0;
        }
        return Math.max(0.0, timedGateOpenUntilMs[index] - elapsedMs);
    }

    /** 下标 {@code index} 的压力板本帧是否被踩住（越界返回 false）。 */
    public boolean isPlatePressed(int index) {
        return index >= 0 && index < platePressed.length && platePressed[index];
    }

    /** 最近一次踩上压力板（上升沿）的逻辑时刻（毫秒）；-1 表示尚未发生。 */
    public double platePressedAtMs() {
        return platePressedAtMs;
    }

    /** 最近一次撞上关闭棘门的逻辑时刻（毫秒）；-1 表示尚未发生。 */
    public double timedGateBlockedAtMs() {
        return timedGateBlockedAtMs;
    }

    /** 暂停 / 恢复逻辑（打开全屏地图时使用；暂停期间 stepFrame 只发布快照）。 */
    public void setPaused(boolean p) {
        this.paused = p;
    }

    public boolean isPaused() {
        return paused;
    }

    public int stomps() {
        return stomps;
    }

    /** 本局带入的武器。 */
    public Weapon weapon() {
        return weapon;
    }

    /** 当前攻击帧（-1 表示空闲）。 */
    public int attackFrame() {
        return attackFrame;
    }

    /** 当前是否正在攻击。 */
    public boolean isAttacking() {
        return attackFrame >= 0;
    }

    /** 箭袋剩余箭数（近战武器恒为 0）。 */
    public int ammo() {
        return ammo;
    }

    /** 武器击杀 / 击破计数（不含踩踏）。 */
    public int weaponKills() {
        return weaponKills;
    }

    /** 当前飞行中的箭矢（只读副本，测试 / 调试用）。 */
    public List<Arrow> arrows() {
        return List.copyOf(arrows);
    }

    /** 当前存活的命中特效（只读副本，测试 / 调试用）。 */
    public List<HitFx> hitFx() {
        return List.copyOf(hitFx);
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
