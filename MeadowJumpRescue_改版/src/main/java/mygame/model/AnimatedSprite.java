package mygame.model;

/**
 * 会播放帧动画的精灵基类。
 *
 * <p>它只回答“当前应该显示第几帧”，不加载图片、不负责绘制；
 * 图集与 {@code BufferedImage} 全部归 view 层管理。</p>
 */
public abstract class AnimatedSprite extends Sprite {

    /** 动画总帧数，至少为 1。 */
    protected final int frameCount;
    /** 当前帧下标。 */
    protected int frame = 0;
    /** 每多少 tick 切换一帧。 */
    protected int ticksPerFrame = 6;
    /** 当前帧已经累计的 tick 数。 */
    protected int tickCount = 0;
    /** 是否正在播放动画；暂停时固定在第 0 帧。 */
    protected boolean animating = true;

    protected AnimatedSprite(int x, int y, int width, int height, int frameCount) {
        super(x, y, width, height);
        this.frameCount = Math.max(1, frameCount);
    }

    /** 推进一帧动画。 */
    protected void advanceAnimation() {
        if (!animating) {
            frame = 0;
            tickCount = 0;
            return;
        }
        tickCount++;
        if (tickCount >= ticksPerFrame) {
            tickCount = 0;
            frame = (frame + 1) % frameCount;
        }
    }

    public int getFrame() {
        return frame;
    }

    public int getFrameCount() {
        return frameCount;
    }

    public void setTicksPerFrame(int v) {
        this.ticksPerFrame = Math.max(1, v);
    }

    public void setAnimating(boolean v) {
        this.animating = v;
    }

    public boolean isAnimating() {
        return animating;
    }
}
