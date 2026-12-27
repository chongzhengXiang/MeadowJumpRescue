package mygame.model;

import java.util.List;

/**
 * 游戏数值与帧常量的<b>唯一来源</b>（对应改版需求说明书 v1.2 表 8）。
 *
 * <p>约定：
 * <ul>
 *   <li>所有帧数、毫秒数、速度、得分常量都只在本类定义一次；</li>
 *   <li>模型层的毫秒制 API（{@code tick(ms)}、{@code ageMs()} 等）统一按
 *       {@code 1 帧 = 1000/60 ms} 换算，不在其它地方再存一套数；</li>
 *   <li>本类不依赖任何 Swing / AWT 类型。</li>
 * </ul>
 */
public final class GameConfig {

    // ===================== 世界与逻辑帧 =====================

    /** 世界（窗口）宽度，像素。 */
    public static final int WORLD_WIDTH = 800;
    /** 世界（窗口）高度，像素。 */
    public static final int WORLD_HEIGHT = 600;
    /** 地面顶部 y 坐标（草方块 32px + 泥土可见 28px）。 */
    public static final int GROUND_TOP = 540;

    /** 逻辑帧步长：1/60 秒，单位纳秒（16_666_667ns）。 */
    public static final long FRAME_NANOS = 16_666_667L;
    /** 逻辑帧步长换算成毫秒：1000/60 ms，供模型层毫秒制 API 使用。 */
    public static final double FRAME_MS = 1000.0 / 60.0;
    /** 单次循环最多连补的帧数，防止卡顿后连锁补帧。 */
    public static final int MAX_CATCHUP_FRAMES = 3;

    // ===================== 物理 =====================

    /** 重力加速度：每帧竖直速度 +1。 */
    public static final int GRAVITY = 1;
    /** 最大下落速度。 */
    public static final int MAX_FALL_SPEED = 15;
    /** 起跳初速度（负数为向上）。 */
    public static final int JUMP_VELOCITY = -15;
    /** 玩家普通行走速度 4.05 px/帧（试玩第二轮：在 4.5 基础上再降 10%）。 */
    public static final double PLAYER_SPEED = 4.05;
    /** 玩家冲刺速度 5.67 px/帧（按住 Shift；在 6.3 基础上再降 10%）。 */
    public static final double SPRINT_SPEED = 5.67;
    /** 下潜：空中加速下落，竖直速度至少 12 px/帧。 */
    public static final int FAST_FALL_SPEED = 12;
    /** 踩踏可踩敌人后的弹起速度（v1.2 定稿：-10 px/帧）。 */
    public static final int STOMP_BOUNCE = -10;

    // ===================== 手感（土狼时间 / 跳跃缓冲 / 顿帧 / 震屏） =====================
    // 这四项只影响操作手感与反馈，不改变任何既有物理数值：起跳初速、重力、最大下落速度全部不变。

    /** 土狼时间：离开地面后仍允许起跳的宽限帧数（6 帧 = 0.1s）。 */
    public static final int COYOTE_FRAMES = 6;
    /** 跳跃缓冲：落地前按下跳跃，落地后仍自动起跳的有效帧数（6 帧 = 0.1s）。 */
    public static final int JUMP_BUFFER_FRAMES = 6;
    /** 踩踏命中的顿帧（hitstop）帧数：冻结逻辑但继续发布快照，制造打击停顿感。 */
    public static final int STOMP_HITSTOP_FRAMES = 3;
    /** 屏幕震动持续帧数（震屏期间只偏移画面，不影响 HUD 与任何判定）。 */
    public static final int SHAKE_FRAMES = 10;
    /** 屏幕震动最大振幅（像素，随剩余帧数线性衰减）。 */
    public static final int SHAKE_PIXELS = 4;

    /** 玩家碰撞盒宽高（像素方块模型，绘制时小兔贴图左右各溢出 2px）。 */
    public static final int PLAYER_WIDTH = 32;
    public static final int PLAYER_HEIGHT = 48;

    // ===================== 计分 =====================

    /** 每枚金币得分。 */
    public static final int PEARL_POINTS = 10;
    /** 每次踩踏击杀得分。 */
    public static final int STOMP_POINTS = 10;

    // ===================== 战斗与状态帧数 =====================

    /** 出场预警：新障碍正式入场前 0.6s（36 帧）在落点闪烁。 */
    public static final int SPAWN_WARNING_FRAMES = 36;
    /** 敌人寿命：900 帧（15s），可由关卡配置覆盖（本版未覆盖）。 */
    public static final int ENEMY_LIFETIME_FRAMES = 900;
    /** 敌人寿命（毫秒，供 ageMs 比较）：900 帧 × 1000/60 ms。 */
    public static final double ENEMY_LIFETIME_MS = ENEMY_LIFETIME_FRAMES * FRAME_MS;
    /** 受击后的硬直帧数：12 帧（0.2s）。 */
    public static final int KNOCKBACK_STUN_FRAMES = 12;
    /** 击退位移像素：18px。 */
    public static final int KNOCKBACK_PIXELS = 18;
    /** 生存 / 关卡受伤后的无敌帧数：90 帧（1.5s）。 */
    public static final int INVINCIBLE_FRAMES = 90;
    /** 限时 / 无限被击退后的无敌帧数：36 帧（0.6s）。 */
    public static final int KNOCKBACK_IFRAME_FRAMES = 36;
    /** 乌龟缩壳时长：0.25s（15 帧），期间不参与碰撞也不计分。 */
    public static final int TURTLE_SHELL_FRAMES = 15;

    // ===================== 生成参数 =====================

    /** 金币生成间隔：3500ms（限时/生存/无限沿用阶段二随机金币生成器）。 */
    public static final long COIN_SPAWN_MS = 3500L;
    /** 场上金币数量上限。 */
    public static final int MAX_COINS = 12;

    /** 石球尺寸与初速度（小数速度，第二轮统一下调 10%：2→1.8、3→2.7）。 */
    public static final double BALL_SPEED_SLOW = 1.8;
    public static final double BALL_SPEED_FAST = 2.7;

    /**
     * 蝙蝠飞行带（含正弦摆动的整个包围盒）：顶部 435 = 地面 540 − 玩家高 48 − 跳跃上升 105，
     * 即蝙蝠最高也不会高过玩家从地面起跳时脚底到达的最高点，保证一定能碰到 / 踩到；
     * 底部 520 距地面留 20px。
     */
    public static final int BAT_BAND_TOP = 435;
    public static final int BAT_BAND_BOTTOM = 520;
    /** 同时在场蝙蝠数量上限（含预警中、未死亡；试玩反馈限制数量）。 */
    public static final int MAX_BATS_ON_SCREEN = 2;

    /** 蝙蝠移动参数：水平速度 1.8（2 再降 10%）；垂直正弦振幅 6–10px 随机，周期 56–96 帧随机，相位随机。 */
    public static final double BAT_SPEED = 1.8;
    public static final int BAT_SINE_AMPLITUDE = 10;
    public static final int BAT_SINE_AMPLITUDE_MIN = 6;
    public static final int BAT_SINE_PERIOD_FRAMES = 72;
    public static final int BAT_SINE_PERIOD_MIN = 56;
    public static final int BAT_SINE_PERIOD_MAX = 96;

    /** 乌龟：水平速度 0.9（1 再降 10%）。 */
    public static final double TURTLE_SPEED = 0.9;
    /** 史莱姆：无水平位移，每 1.2–1.6s 起跳一次，初速 vy=-10（-11 按 10% 下调后取整）。 */
    public static final int SLIME_JUMP_VELOCITY = -10;
    public static final int SLIME_JUMP_MIN_FRAMES = 72;
    public static final int SLIME_JUMP_MAX_FRAMES = 96;
    /** 史莱姆落地压扁帧数。 */
    public static final int SLIME_SQUASH_FRAMES = 2;
    /** 刺猬：贴地滚动速度 1.8（2 再降 10%）。 */
    public static final double HEDGEHOG_SPEED = 1.8;

    /** 压测模式开关：由 JVM 参数 -Dgame.stress=true 打开。 */
    public static final boolean STRESS = Boolean.getBoolean("game.stress");
    /** 压测模式下的生成间隔。 */
    public static final int STRESS_SPAWN_MS = 1;
    /** 压测模式下的金币上限。 */
    public static final int STRESS_MAX_COINS = 200;

    /** 浮空平台的数据载体：不可变，只描述位置和尺寸。 */
    public record Platform(int x, int y, int width, int height) { }

    /** 私有构造器：常量类不允许被实例化。 */
    private GameConfig() {
        throw new AssertionError("GameConfig is a constants holder and must not be instantiated");
    }

    /** 便捷方法：把帧数换算成毫秒（1 帧 = 1000/60 ms）。 */
    public static double framesToMs(int frames) {
        return frames * FRAME_MS;
    }

    /** 保留的兼容入口：空列表，真正的布局已拆分到 {@link LevelCatalog} 的三套布局。 */
    public static List<Platform> noPlatforms() {
        return List.of();
    }
}
