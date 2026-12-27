package mygame.model;

import java.util.ArrayList;
import java.util.List;

/**
 * 幽灵回放轨迹（模型层，纯数据）：记录一局中每一帧玩家的绘制位置，用于「与过去的自己同屏」。
 *
 * <p>只存渲染需要的四个量：碰撞盒左上角 x / y、姿态序号、朝向。不存输入、也不重放输入，
 * 因为障碍与金币是随机生成的，同一串输入重放不出同一局；而位置轨迹与随机性无关，永远可复现。</p>
 *
 * <p>轨迹按下标与帧号一一对齐：{@code samples.get(k)} 就是第 k 帧的位置，
 * 越界（幽灵已经跑完）时 {@link #at(long)} 返回 {@code null}，视图层据此停止绘制。</p>
 */
public final class GhostTrace {

    /** 单帧采样：与 {@code FrameSnapshot.PlayerView} 的绘制字段一致（不存无敌闪烁等瞬时状态）。 */
    public record Sample(int x, int y, int pose, boolean facingLeft) {
    }

    private static final GhostTrace EMPTY = new GhostTrace(List.of());

    private final List<Sample> samples;

    private GhostTrace(List<Sample> samples) {
        this.samples = samples;
    }

    /** 空轨迹（没有历史记录时的默认值）。 */
    public static GhostTrace empty() {
        return EMPTY;
    }

    /** 由采样列表构造不可变轨迹（拷贝一份，调用方之后改动列表不影响本对象）。 */
    public static GhostTrace of(List<Sample> samples) {
        if (samples == null) {
            throw new IllegalArgumentException("samples must not be null");
        }
        if (samples.isEmpty()) {
            return EMPTY;
        }
        List<Sample> copy = new ArrayList<>(samples.size());
        for (Sample s : samples) {
            if (s == null) {
                throw new IllegalArgumentException("ghost sample must not be null");
            }
            copy.add(s);
        }
        return new GhostTrace(List.copyOf(copy));
    }

    /** 轨迹总帧数。 */
    public int frames() {
        return samples.size();
    }

    public boolean isEmpty() {
        return samples.isEmpty();
    }

    /** 第 {@code frameIndex} 帧的采样；越界或负数返回 {@code null}。 */
    public Sample at(long frameIndex) {
        if (frameIndex < 0 || frameIndex >= samples.size()) {
            return null;
        }
        return samples.get((int) frameIndex);
    }

    /** 全部采样（不可变）。 */
    public List<Sample> samples() {
        return samples;
    }

    @Override
    public boolean equals(Object o) {
        return this == o || (o instanceof GhostTrace other && samples.equals(other.samples));
    }

    @Override
    public int hashCode() {
        return samples.hashCode();
    }

    @Override
    public String toString() {
        return "GhostTrace[" + samples.size() + " frames]";
    }
}
