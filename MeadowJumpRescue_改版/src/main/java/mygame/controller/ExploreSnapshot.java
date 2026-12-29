package mygame.controller;

import java.util.BitSet;
import java.util.List;
import mygame.model.GameState;
import mygame.model.Weapon;

/**
 * 探索闯关每帧发布给界面（EDT）的只读快照：相机偏移、玩家、金币、敌人、检查点、终点与结算结果。
 *
 * <p>与单人模式的 {@link FrameSnapshot}、双人模式的 {@link CoopSnapshot} 相互独立，不改动既有模式。
 * 其中玩家 / 金币 / 敌人的视图记录复用 {@link FrameSnapshot} 的嵌套类型，视图层可直接复用同一套像素绘制函数。</p>
 */
public record ExploreSnapshot(
        int levelNumber,
        String levelName,
        /** 相机左边界的世界坐标（只读）：场景各层按 x - camX 绘制。 */
        int camX,
        long frameIndex,
        double elapsedMs,
        int lives,
        int initialLives,
        FrameSnapshot.PlayerView player,
        List<FrameSnapshot.CoinView> coins,
        List<FrameSnapshot.EnemyView> enemies,
        List<CheckpointView> checkpoints,
        int goalX,
        int goalY,
        int coinsCollected,
        int coinsTotal,
        int stomps,
        /** 最近激活的检查点下标：-1 表示尚未激活任何检查点（重生点 = 关卡出生点）。 */
        int activeCheckpoint,
        /** 最近一次激活检查点的逻辑时刻（毫秒）；-1 表示尚未激活过。 */
        double checkpointActivatedAtMs,
        boolean justJumped,
        boolean justLanded,
        GameState.Outcome outcome,
        /** 小地图迷雾快照：格网尺寸、已探索位图、格数 / 百分比。 */
        FogView fog,
        /** 震屏剩余帧数：>0 时视图层按剩余帧数偏移场景绘制。 */
        int shakeFrames,
        /** 支线晶石（含是否已拾取），顺序与关卡数据一致。 */
        List<PearlView> pearls,
        int pearlsCollected,
        int pearlsTotal,
        /** 钥匙（含是否已拾取）；与闸门下标一一对应。 */
        List<KeyView> keys,
        /** 藤蔓闸门（locked=true 表示尚未被对应钥匙打开）。 */
        List<GateView> gates,
        /** 最近一次拾取钥匙 / 撞上锁闭闸门的逻辑时刻（毫秒）；-1 表示尚未发生。 */
        double keyTakenAtMs,
        double gateBlockedAtMs,
        /** 本局最近一次新点亮房间的下标（房间块迷雾，驱动 0.8s 闪边）；-1 表示尚无新点亮（构造期点亮不计）。 */
        int revealedRoom,
        /** 最近一次新点亮房间的逻辑时刻（毫秒）；-1 表示尚无新点亮。 */
        double roomRevealedAtMs,
        /** 武器与攻击状态（D 阶段：短刃 / 长枪 / 短弓，当前攻击帧与箭袋）。 */
        WeaponView weapon,
        /** 飞行中的箭矢（短弓；每帧只读视图）。 */
        List<ArrowView> arrows,
        /** 武器命中星爆特效（存活 12 帧，无血花）。 */
        List<HitFxView> hitFx,
        /** 武器击杀 / 击破累计次数（盾龟缩壳也计入；界面用相邻快照差值播放命中音效）。 */
        int weaponKills,
        /** 本帧按 J 但因箭袋为空被拒（只存活 1 帧；界面据此播放「没箭了」提示音）。 */
        boolean attackDenied,
        /** 尚未破坏的可破坏藤蔓墙（C2；hp/maxHp 驱动裂纹绘制）。 */
        List<WallView> walls,
        /** 本局已破开的藤蔓墙数（含从检查点重开时位于检查点左侧默认已破的墙）。 */
        int wallsBroken,
        /** 本关藤蔓墙总数（第 1 关为 0）。 */
        int wallsTotal,
        /** 累计命中藤蔓墙次数（含击破那一下；界面用相邻快照差值播放命中音效）。 */
        int wallHits,
        /** 最近一次撞上未破藤蔓墙 / 命中墙 / 破墙的逻辑时刻（毫秒）；-1 表示尚未发生。 */
        double wallBlockedAtMs,
        double wallHitAtMs,
        double wallBrokenAtMs,
        /** 压力板（C3；pressed=本帧玩家正踩住）。 */
        List<PlateView> plates,
        /** 限时藤门（C3；open=当前开启，remainMs/openMs 驱动倒计时条）。 */
        List<TimedGateView> timedGates,
        /** 最近一次踩上压力板（上升沿）/ 撞上关闭棘门的逻辑时刻（毫秒）；-1 表示尚未发生。 */
        double platePressedAtMs,
        double timedGateBlockedAtMs) {

    /** 检查点旗子的绘制状态。 */
    public record CheckpointView(int x, int y, int width, int height, boolean active) {
    }

    /** 支线晶石绘制状态：x/y 为拾取盒左上角（边长见 {@code ExploreLevel.PEARL_SIZE}）。 */
    public record PearlView(int x, int y, boolean collected) {
    }

    /** 钥匙绘制状态：x/y 为拾取盒左上角（尺寸见 {@code ExploreLevel.KEY_WIDTH/KEY_HEIGHT}）。 */
    public record KeyView(int x, int y, boolean collected) {
    }

    /** 藤蔓闸门绘制 / 阻挡状态。 */
    public record GateView(int x, int y, int width, int height, boolean locked) {
    }

    /** 武器与攻击状态：{@code attackFrame=-1} 表示空闲；{@code quiver} 为箭袋容量（近战为 0）。 */
    public record WeaponView(Weapon weapon, int attackFrame, int ammo, int quiver) {
        /** 当前是否正在攻击（前摇 / 命中 / 收招任一阶段）。 */
        public boolean attacking() {
            return attackFrame >= 0;
        }
    }

    /** 飞行中的箭矢视图：x/y 为 16×6 命中盒左上角（世界坐标）。 */
    public record ArrowView(int x, int y, boolean facingLeft) {
    }

    /** 命中星爆特效视图：位置为被命中敌人的碰撞盒，{@code ageFrames}/{@code maxAgeFrames} 驱动渐隐与外扩。 */
    public record HitFxView(int x, int y, int width, int height,
                            int ageFrames, int maxAgeFrames, boolean facingLeft) {
    }

    /** 可破坏藤蔓墙视图（C2）：只包含尚未破坏的墙；{@code hp}/{@code maxHp} 驱动裂纹绘制。 */
    public record WallView(int x, int y, int width, int height, int hp, int maxHp) {
    }

    /** 压力板视图（C3）：{@code pressed} 表示本帧玩家正踩在板上（驱动板下沉与亮面）。 */
    public record PlateView(int x, int y, int width, int height, boolean pressed) {
    }

    /** 限时藤门视图（C3）：{@code remainMs} 为剩余开启毫秒（关闭时为 0，刚开启时等于 {@code openMs}）。 */
    public record TimedGateView(int x, int y, int width, int height,
                                boolean open, double remainMs, int openMs) {
    }

    /**
     * 小地图迷雾的只读快照：位图按行优先（{@code row * cols + col}）保存，构造与读取都做副本，
     * 外部修改不会影响控制器的真实探索状态。
     */
    public record FogView(int cols, int rows, BitSet explored,
                          int exploredCount, int totalCells, int percent) {
        public FogView {
            if (cols <= 0 || rows <= 0) {
                throw new IllegalArgumentException("fog grid must be positive: " + cols + "x" + rows);
            }
            explored = explored == null ? new BitSet() : (BitSet) explored.clone();
        }

        @Override
        public BitSet explored() {
            return (BitSet) explored.clone();
        }

        /** 第 {@code col} 列、第 {@code row} 行是否已探索（越界返回 false）。 */
        public boolean isExplored(int col, int row) {
            if (col < 0 || col >= cols || row < 0 || row >= rows) {
                return false;
            }
            return explored.get(row * cols + col);
        }
    }
}
