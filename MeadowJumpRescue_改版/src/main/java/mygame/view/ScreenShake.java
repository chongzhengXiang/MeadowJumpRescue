package mygame.view;

import java.awt.Graphics2D;
import java.awt.geom.AffineTransform;
import mygame.model.GameConfig;

/**
 * 震屏（视图层）：把整幅场景平移几个像素，不影响 HUD，也不参与任何玩法判定。
 *
 * <p>偏移量由「快照帧号 + 剩余震屏帧数」确定性推算，不使用随机数：同一份快照永远画出同一偏移，
 * 因此结算 / 暂停浮层把游戏画面垫在底下时不会残留抖动。振幅随剩余帧数线性衰减到 1px。</p>
 */
public final class ScreenShake {

    private ScreenShake() {
        throw new AssertionError("ScreenShake is a utility class");
    }

    /**
     * 若仍在震屏窗口内，把画布原点平移一个衰减中的像素偏移。
     * 本方法只负责 translate，调用方需自行恢复变换（见 {@link #push}）。
     */
    public static void apply(Graphics2D g, long frameIndex, int shakeFrames) {
        if (shakeFrames <= 0) {
            return;
        }
        int amp = Math.max(1, Math.min(GameConfig.SHAKE_PIXELS,
                shakeFrames * GameConfig.SHAKE_PIXELS / GameConfig.SHAKE_FRAMES));
        long h = (frameIndex * 31L + shakeFrames * 17L) * 0x9E3779B97F4A7C15L;
        int dx = ((int) ((h >>> 20) % 3) - 1) * amp;
        int dy = ((int) ((h >>> 28) % 3) - 1) * amp;
        g.translate(dx, dy);
    }

    /**
     * 记下当前变换后施加震屏偏移，返回原变换供调用方在绘制结束后
     * {@code g.setTransform(saved)} 还原（保证 HUD 不跟着抖）。
     */
    public static AffineTransform push(Graphics2D g, long frameIndex, int shakeFrames) {
        AffineTransform saved = g.getTransform();
        apply(g, frameIndex, shakeFrames);
        return saved;
    }
}
