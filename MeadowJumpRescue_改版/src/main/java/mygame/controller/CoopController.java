package mygame.controller;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.concurrent.locks.LockSupport;
import mygame.model.CoopCatalog;
import mygame.model.CoopElement;
import mygame.model.CoopLevel;
import mygame.model.GameConfig;
import mygame.model.GameState;
import mygame.model.GhostRecorder;
import mygame.model.GhostTrace;
import mygame.model.Platforms;
import mygame.model.Player;
import mygame.model.Sprite;

/**
 * 双人闯关控制器：固定 1/60s 逻辑帧循环，同时驱动炎（玩家 1）与霜（玩家 2）。
 *
 * <p>与单人模式的 {@link GameController} 完全独立：不生成敌人 / 金币 / 石球，
 * 只跑“输入 → 物理 → 平台落地 → 机关（压力板 / 吊桥）→ 交互（晶石 / 护符 / 元素池 / 出口门）→ 发布快照”。
 * 两位角色共用同一套移动与跳跃物理，差别只在元素：炎能安全走熔岩池、怕水池；霜相反。</p>
 *
 * <p>规则要点：</p>
 * <ul>
 *   <li>共享爱心：任意一人碰到克制的元素池扣 1 颗心并回出生点（短暂无敌），扣完判失败；</li>
 *   <li>护符：任意人拾取后持有，下一次（该角色）受伤时自动抵消并回出生点，不扣心；</li>
 *   <li>晶石：只有同属性角色能拾取（红晶石只有炎能拿、蓝晶石只有霜能拿）；</li>
 *   <li>压力板：任意角色站在板上即压住；被压住时对应的吊桥升起成为可站立平台；</li>
 *   <li>过关：炎站进红门、霜站进蓝门，同一帧两人都在各自门内即过关；</li>
 *   <li>没有倒计时：用时只用于记录与结算展示。</li>
 * </ul>
 */
public class CoopController {

    private static final int PLAYER_COUNT = 2;
    /** 落地音效最小下落速度：与单人模式一致，轻贴地面不触发落地音效。 */
    private static final double LAND_SOUND_MIN_FALL_SPEED = 4.0;

    private final CoopLevel level;
    private final Player[] players = new Player[PLAYER_COUNT];
    private final InputState[] inputs = {new InputState(), new InputState()};
    private final int[] spawnX = new int[PLAYER_COUNT];
    private final int[] spawnY = new int[PLAYER_COUNT];

    private final List<GameConfig.Platform> activePlatforms = new ArrayList<>();
    private final boolean[] crystalAlive;
    private final boolean[] platePressed;
    private final boolean[] bridgeUp;
    private final boolean[] atDoor = new boolean[PLAYER_COUNT];
    private final boolean[] jumpPoked = new boolean[PLAYER_COUNT];
    private final boolean[] landPoked = new boolean[PLAYER_COUNT];
    private final int[] collected = new int[PLAYER_COUNT];
    private final int[] total = new int[PLAYER_COUNT];

    private boolean charmOnField;
    private int charmHolder = -1;
    private int lives;
    private double elapsedMs = 0;
    private long frameIndex = 0;
    private GameState.Outcome outcome = GameState.Outcome.NONE;

    private volatile CoopSnapshot snapshot;
    /** 震屏剩余帧数：>0 时随快照发布，视图层据此偏移场景（不影响判定）。 */
    private int shakeFrames;
    /** 两名玩家各自的幽灵轨迹（本关最佳记录）：可为 null。 */
    private GhostTrace ghost0;
    private GhostTrace ghost1;
    /** 两名玩家各自的录制器：每帧记录位置，过关刷新纪录时冻结为轨迹。 */
    private final GhostRecorder[] ghostRecorders = {new GhostRecorder(), new GhostRecorder()};
    /** 已录制的最后一帧帧号：同一帧重发快照时不重复记录。 */
    private long lastRecordedFrame = -1;
    private volatile boolean running = false;
    private volatile Thread loopThread;

    public CoopController(CoopLevel level) {
        if (level == null) {
            throw new IllegalArgumentException("coop level must not be null");
        }
        this.level = level;
        for (int i = 0; i < PLAYER_COUNT; i++) {
            CoopElement el = CoopElement.ofPlayer(i);
            CoopLevel.Spawn sp = level.spawnOf(el);
            spawnX[i] = sp.x();
            spawnY[i] = sp.y();
            Player p = new Player(sp.x(), sp.y());
            p.vy = 0;
            p.onGround = sp.y() + p.height >= GameConfig.GROUND_TOP;
            players[i] = p;
            total[i] = level.crystalTotal(el);
        }
        crystalAlive = new boolean[level.crystals().size()];
        Arrays.fill(crystalAlive, true);
        platePressed = new boolean[level.plates().size()];
        bridgeUp = new boolean[level.bridges().size()];
        charmOnField = level.charm() != null;
        lives = level.initialLives();
        rebuildActivePlatforms();
        publish();
    }

    // ===================== 生命周期 =====================

    /** 启动逻辑帧线程（守护线程）。 */
    public synchronized void start() {
        if (running) {
            return;
        }
        running = true;
        Thread t = new Thread(this::loop, "coop-loop");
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
        Arrays.fill(jumpPoked, false);
        Arrays.fill(landPoked, false);
        if (outcome != GameState.Outcome.NONE) {
            publish();
            return;
        }
        if (shakeFrames > 0) {
            shakeFrames--;
        }
        // 步 1：读两名玩家的输入快照（各自清掉跳跃边沿）
        FrameInput[] ins = new FrameInput[PLAYER_COUNT];
        for (int i = 0; i < PLAYER_COUNT; i++) {
            ins[i] = inputs[i].snapshot();
        }
        frameIndex++;
        elapsedMs += GameConfig.FRAME_MS;

        // 步 2：输入作用于各自角色
        for (int i = 0; i < PLAYER_COUNT; i++) {
            applyInput(i, ins[i]);
        }
        // 步 3：全量更新（重力 / 位移 / 姿态）
        for (Player p : players) {
            p.update(1.0);
        }
        // 记录落地前状态
        boolean[] airBefore = new boolean[PLAYER_COUNT];
        double[] fallBefore = new double[PLAYER_COUNT];
        for (int i = 0; i < PLAYER_COUNT; i++) {
            airBefore[i] = !players[i].onGround;
            fallBefore[i] = players[i].vy;
        }
        // 步 4：平台落地与夹回世界
        resolveLandingAndClamp();
        for (int i = 0; i < PLAYER_COUNT; i++) {
            if (airBefore[i] && players[i].onGround && fallBefore[i] >= LAND_SOUND_MIN_FALL_SPEED) {
                landPoked[i] = true;
            }
        }
        // 步 5：机关（压力板 → 吊桥），本帧起生效
        updateMechanisms();
        // 步 6：交互（晶石 / 护符 / 元素池 / 出口门）
        interactions();
        // 步 7：状态计时器（硬直 / 无敌帧）
        for (int i = 0; i < PLAYER_COUNT; i++) {
            Player p = players[i];
            if (p.stunFrames > 0) {
                p.stunFrames--;
            }
            if (p.invincibleFrames > 0) {
                p.invincibleFrames--;
            }
        }
        // 步 8：发布只读快照
        publish();
    }

    private void applyInput(int index, FrameInput in) {
        Player p = players[index];
        if (p.isStunned()) {
            p.vx = 0;
            return;
        }
        int dir = 0;
        if (in.left() && !in.right()) {
            dir = -1;
        } else if (in.right() && !in.left()) {
            dir = 1;
        }
        p.setSprinting(false);
        p.setMoveVelocity(dir * GameConfig.PLAYER_SPEED);
        if (in.jump()) {
            // 跳跃缓冲：空中按下也先记下，落地后自动起跳（与单人模式共用同一套 Player 逻辑）
            p.jumpBufferFrames = GameConfig.JUMP_BUFFER_FRAMES;
        }
        if (p.jumpBufferFrames > 0 && p.jump()) {
            jumpPoked[index] = true;
        }
        if (in.down()) {
            boolean dropped = p.onGround
                    && p.dropThrough(Platforms.supportingPlatform(p, activePlatforms));
            if (!dropped) {
                p.fastFall();
            }
        }
    }

    private void resolveLandingAndClamp() {
        for (Player p : players) {
            Platforms.resolveVertical(p, activePlatforms);
            clampToWorld(p);
        }
    }

    private static void clampToWorld(Sprite s) {
        if (s.x < 0) {
            s.x = 0;
        }
        if (s.x > GameConfig.WORLD_WIDTH - s.width) {
            s.x = GameConfig.WORLD_WIDTH - s.width;
        }
        if (s.y < 0) {
            s.y = 0;
            if (s.vy < 0) {
                s.vy = 0;
            }
        }
        if (s.y + s.height > GameConfig.GROUND_TOP) {
            s.y = GameConfig.GROUND_TOP - s.height;
            s.vy = 0;
            s.onGround = true;
        }
    }

    // ===================== 机关 =====================

    private void updateMechanisms() {
        List<CoopLevel.Plate> plates = level.plates();
        for (int j = 0; j < plates.size(); j++) {
            CoopLevel.Plate pl = plates.get(j);
            boolean pressed = false;
            for (Player p : players) {
                if (p.onGround && p.y + p.height == pl.y()
                        && overlapsX(p.x, p.width, pl.x(), pl.width())) {
                    pressed = true;
                    break;
                }
            }
            platePressed[j] = pressed;
        }
        boolean changed = false;
        List<CoopLevel.Bridge> bridges = level.bridges();
        for (int k = 0; k < bridges.size(); k++) {
            boolean up = false;
            for (int j = 0; j < plates.size(); j++) {
                if (platePressed[j] && plates.get(j).bridgeIndex() == k) {
                    up = true;
                    break;
                }
            }
            if (bridgeUp[k] != up) {
                bridgeUp[k] = up;
                changed = true;
            }
        }
        if (changed) {
            rebuildActivePlatforms();
        }
    }

    private void rebuildActivePlatforms() {
        activePlatforms.clear();
        activePlatforms.addAll(level.platforms());
        List<CoopLevel.Bridge> bridges = level.bridges();
        for (int k = 0; k < bridges.size(); k++) {
            if (bridgeUp[k]) {
                CoopLevel.Bridge b = bridges.get(k);
                activePlatforms.add(new GameConfig.Platform(b.x(), b.y(), b.width(), b.height()));
            }
        }
    }

    // ===================== 交互 =====================

    private void interactions() {
        // 1) 晶石：只有同属性角色能拾取
        List<CoopLevel.Crystal> crystals = level.crystals();
        for (int idx = 0; idx < crystals.size(); idx++) {
            if (!crystalAlive[idx]) {
                continue;
            }
            CoopLevel.Crystal c = crystals.get(idx);
            int owner = c.element().playerIndex();
            if (overlaps(players[owner], c.x(), c.y(), CoopLevel.CRYSTAL_SIZE, CoopLevel.CRYSTAL_SIZE)) {
                crystalAlive[idx] = false;
                collected[owner]++;
            }
        }
        // 2) 护符：任意角色碰到即拾取
        CoopLevel.Charm charm = level.charm();
        if (charmOnField && charm != null) {
            for (int i = 0; i < PLAYER_COUNT; i++) {
                if (overlaps(players[i], charm.x(), charm.y(),
                        CoopLevel.CHARM_SIZE, CoopLevel.CHARM_SIZE)) {
                    charmOnField = false;
                    charmHolder = i;
                    break;
                }
            }
        }
        // 3) 元素池：异属性受伤（已无敌者跳过）
        boolean failed = false;
        for (int i = 0; i < PLAYER_COUNT && !failed; i++) {
            Player p = players[i];
            if (p.isInvincible()) {
                continue;
            }
            CoopElement self = CoopElement.ofPlayer(i);
            for (CoopLevel.Pool pool : level.pools()) {
                if (self.hurtBy(pool.element())
                        && overlaps(p, pool.x(), pool.y(), pool.width(), pool.height())) {
                    damagePlayer(i);
                    if (outcome == GameState.Outcome.FAILED) {
                        failed = true;
                    }
                    break;
                }
            }
        }
        if (failed) {
            return;
        }
        // 4) 出口门：水平中心落在各自门框内 + 竖直方向与门相交
        for (int i = 0; i < PLAYER_COUNT; i++) {
            atDoor[i] = inDoor(players[i], level.doorOf(CoopElement.ofPlayer(i)));
        }
        if (atDoor[0] && atDoor[1]) {
            outcome = GameState.Outcome.CLEARED;
        }
    }

    /** 受伤处理：有护符则消耗护符抵消，否则扣 1 颗共享爱心并回出生点。 */
    private void damagePlayer(int index) {
        shakeFrames = GameConfig.SHAKE_FRAMES; // 受伤震屏：让两名玩家都立刻注意到有人踩进异属性池
        if (charmHolder == index) {
            charmHolder = -1;
            respawn(index);
            return;
        }
        lives--;
        if (lives <= 0) {
            lives = 0;
            outcome = GameState.Outcome.FAILED;
            return;
        }
        respawn(index);
    }

    private void respawn(int index) {
        Player p = players[index];
        p.respawnAt(spawnX[index], spawnY[index]);
        p.beginInvincible(GameConfig.INVINCIBLE_FRAMES);
    }

    private static boolean inDoor(Player p, CoopLevel.Door d) {
        int center = p.x + p.width / 2;
        boolean horizontal = center >= d.x() && center <= d.x() + d.width();
        boolean vertical = p.y < d.y() + d.height() && p.y + p.height > d.y();
        return horizontal && vertical;
    }

    private static boolean overlaps(Player p, int x, int y, int w, int h) {
        return p.x < x + w && p.x + p.width > x && p.y < y + h && p.y + p.height > y;
    }

    private static boolean overlapsX(int ax, int aw, int bx, int bw) {
        return ax < bx + bw && ax + aw > bx;
    }

    // ===================== 发布快照 =====================

    private void publish() {
        List<CoopSnapshot.CrystalView> views = new ArrayList<>();
        List<CoopLevel.Crystal> crystals = level.crystals();
        for (int idx = 0; idx < crystals.size(); idx++) {
            if (crystalAlive[idx]) {
                CoopLevel.Crystal c = crystals.get(idx);
                views.add(new CoopSnapshot.CrystalView(c.x(), c.y(), c.element().ordinal()));
            }
        }
        CoopSnapshot.PlayerView[] pv = new CoopSnapshot.PlayerView[PLAYER_COUNT];
        for (int i = 0; i < PLAYER_COUNT; i++) {
            Player p = players[i];
            pv[i] = new CoopSnapshot.PlayerView(
                    p.x, p.y, p.width, p.height, p.pose().ordinal(),
                    p.isFacingLeft(), p.onGround, p.isInvincible(), p.flashOn(frameIndex),
                    charmHolder == i, jumpPoked[i], landPoked[i]);
        }
        int plateMask = 0;
        for (int j = 0; j < platePressed.length; j++) {
            if (platePressed[j]) {
                plateMask |= (1 << j);
            }
        }
        int bridgeMask = 0;
        for (int k = 0; k < bridgeUp.length; k++) {
            if (bridgeUp[k]) {
                bridgeMask |= (1 << k);
            }
        }
        snapshot = new CoopSnapshot(
                level.number(),
                frameIndex,
                elapsedMs,
                lives,
                level.initialLives(),
                pv[0],
                pv[1],
                List.copyOf(views),
                charmOnField,
                charmHolder,
                collected[0],
                collected[1],
                total[0],
                total[1],
                plateMask,
                bridgeMask,
                atDoor[0],
                atDoor[1],
                outcome,
                shakeFrames,
                ghostView(0),
                ghostView(1));
        // 录制本帧两名玩家的位置：只在帧号真正前进时记一条，同一帧重发不插入重复帧
        if (frameIndex != lastRecordedFrame) {
            lastRecordedFrame = frameIndex;
            for (int i = 0; i < PLAYER_COUNT; i++) {
                Player p = players[i];
                ghostRecorders[i].record(p.x, p.y, p.pose().ordinal(), p.isFacingLeft());
            }
        }
    }

    /** 取第 {@code index} 名玩家的幽灵在当帧的绘制状态；无记录或幽灵已跑完时为 null。 */
    private CoopSnapshot.GhostView ghostView(int index) {
        GhostTrace trace = index == 0 ? ghost0 : ghost1;
        if (trace == null) {
            return null;
        }
        GhostTrace.Sample s = trace.at(frameIndex);
        return s == null ? null : new CoopSnapshot.GhostView(s.x(), s.y(), s.pose(), s.facingLeft());
    }

    /**
     * 设置本关要回放的两条幽灵轨迹（本关最佳记录）；任一条可为 null / 空。
     * 在开局前调用即可，按帧号与当前对局对齐。
     */
    public void setGhosts(GhostTrace p1Trace, GhostTrace p2Trace) {
        this.ghost0 = p1Trace == null || p1Trace.isEmpty() ? null : p1Trace;
        this.ghost1 = p2Trace == null || p2Trace.isEmpty() ? null : p2Trace;
        // 立即重发一次当前帧快照：开局前调用时，界面拿到的首帧快照就带着幽灵
        publish();
    }

    /** 第 {@code index} 名玩家本局录制到的位置轨迹（过关刷新纪录时交给界面层落盘）。 */
    public GhostTrace ghostTrace(int index) {
        if (index < 0 || index >= PLAYER_COUNT) {
            throw new IllegalArgumentException("coop player index out of range: " + index);
        }
        return ghostRecorders[index].toTrace();
    }

    // ===================== 只读访问 / 测试入口 =====================

    public CoopLevel level() {
        return level;
    }

    /** 第 {@code index} 名玩家的输入区（0 = 炎 / P1，1 = 霜 / P2）。 */
    public InputState input(int index) {
        if (index < 0 || index >= PLAYER_COUNT) {
            throw new IllegalArgumentException("coop player index out of range: " + index);
        }
        return inputs[index];
    }

    /** 第 {@code index} 名玩家的模型对象（测试用；游戏界面只读快照）。 */
    public Player player(int index) {
        if (index < 0 || index >= PLAYER_COUNT) {
            throw new IllegalArgumentException("coop player index out of range: " + index);
        }
        return players[index];
    }

    public CoopSnapshot snapshot() {
        return snapshot;
    }

    public int lives() {
        return lives;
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

    /** 本关第 1 关编号的便捷方法（供测试 / 调试）。 */
    public static CoopLevel firstLevel() {
        return CoopCatalog.level(1);
    }
}
