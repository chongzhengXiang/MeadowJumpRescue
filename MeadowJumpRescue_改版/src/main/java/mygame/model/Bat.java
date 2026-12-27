package mygame.model;

/**
 * 小蝙蝠：32×20px，在可及空域带（顶部 435–520，不超过玩家地面起跳脚底最高点）内水平往返，
 * 叠加随机相位 / 振幅（6–10px）/ 周期（56–96 帧）的正弦起伏；无重力、可穿平台；
 * 速度 2；扇翅 2 帧；可从上方踩死。同屏数量上限见 {@link GameConfig#MAX_BATS_ON_SCREEN}。
 */
public class Bat extends Enemy {

    public static final int WIDTH = 32;
    public static final int HEIGHT = 20;
    public static final int FRAMES = 2;

    /** 正弦中心高度（出生时的 y）。 */
    private final int baseY;
    /** 垂直振幅（px，6–10 随机）。 */
    private final int amplitude;
    /** 正弦周期（帧，56–96 随机）。 */
    private final int periodFrames;
    /** 相位累计（帧，出生时随机）。 */
    private double phase;

    /** 固定轨迹构造（供测试与旧调用方使用）：相位 0、默认振幅与周期。 */
    public Bat(int x, int y, int direction) {
        this(x, y, direction, 0.0, GameConfig.BAT_SINE_AMPLITUDE, GameConfig.BAT_SINE_PERIOD_FRAMES);
    }

    /** 随机轨迹构造：相位 / 振幅 / 周期由生成器随机给定，且整条轨迹保持在可及飞行带内。 */
    public Bat(int x, int y, int direction, double phase, int amplitude, int periodFrames) {
        super(EnemyKind.BAT, x, y, WIDTH, HEIGHT, FRAMES, 6);
        this.baseY = y;
        this.amplitude = Math.max(0, amplitude);
        this.periodFrames = Math.max(1, periodFrames);
        this.phase = phase;
        setHorizontalVelocity((direction < 0 ? -1 : 1) * GameConfig.BAT_SPEED);
        setTicksPerFrame(6);
    }

    public int baseY() {
        return baseY;
    }

    public int amplitude() {
        return amplitude;
    }

    public int periodFrames() {
        return periodFrames;
    }

    @Override
    public void update(double delta) {
        if (!spawned) {
            return; // 预警期间停在落点闪烁，不移动
        }
        advanceAnimation();
        moveHorizontal(delta);
        bounceAtWorldEdges();
        phase += delta;
        prevY = y;
        double offset = amplitude
                * Math.sin(2 * Math.PI * phase / periodFrames);
        y = baseY + (int) Math.round(offset);
    }

    @Override
    public boolean usesGravity() {
        return false;
    }
}
