package mygame.model;

/**
 * 武器命中的星爆特效状态（只保存位置、尺寸与年龄，像素绘制在 {@code view.WeaponArt}）。
 *
 * <p>存活 {@link #MAX_AGE_FRAMES} 帧：无血花，只有白闪 + 八向像素星点外扩；朝向用于让星点
 * 略偏向武器来向。控制器每帧 {@link #tick()}，过期后从列表移除。</p>
 */
public class HitFx {

    /** 特效总帧数（12 帧 ≈ 0.2s）。 */
    public static final int MAX_AGE_FRAMES = 12;

    /** 被命中敌人的碰撞盒（世界坐标）。 */
    public final int x;
    public final int y;
    public final int width;
    public final int height;
    /** 命中方向：true 表示朝左命中（特效略向左展开），false 朝右。 */
    public final boolean facingLeft;
    /** 已存活帧数（0 起，每帧 +1）。 */
    public int ageFrames = 0;

    public HitFx(int x, int y, int width, int height, boolean facingLeft) {
        this.x = x;
        this.y = y;
        this.width = width;
        this.height = height;
        this.facingLeft = facingLeft;
    }

    /** 推进一帧。 */
    public void tick() {
        ageFrames++;
    }

    /** 是否已播完（达到 {@link #MAX_AGE_FRAMES} 后由控制器移除）。 */
    public boolean expired() {
        return ageFrames >= MAX_AGE_FRAMES;
    }

    /** 播放进度 0..1（渲染按它渐隐与外扩）。 */
    public double progress() {
        return Math.max(0.0, Math.min(1.0, ageFrames / (double) MAX_AGE_FRAMES));
    }

    /** 特效中心 x。 */
    public int centerX() {
        return x + width / 2;
    }

    /** 特效中心 y。 */
    public int centerY() {
        return y + height / 2;
    }
}
