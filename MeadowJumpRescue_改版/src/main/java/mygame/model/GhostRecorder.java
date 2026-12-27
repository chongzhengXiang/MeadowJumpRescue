package mygame.model;

import java.util.ArrayList;
import java.util.List;

/**
 * 幽灵录制器：控制器每帧喂一条位置采样，结束时冻结成不可变的 {@link GhostTrace}。
 *
 * <p>控制器只在「逻辑帧号真正前进」时调用 {@link #record}，因此顿帧（hitstop）与
 * 结算后重发同一帧快照都不会插入重复帧，轨迹下标与帧号始终一一对齐。</p>
 *
 * <p>上限 {@link #MAX_FRAMES}（30 分钟 @60fps）只是防止无限模式长时间挂机把内存撑大，
 * 超过上限后不再记录，已有轨迹仍可用于回放。</p>
 */
public final class GhostRecorder {

    /** 单局最多记录的帧数（30 分钟 @60fps，约 108000 帧 / 324KB 原始数据）。 */
    public static final int MAX_FRAMES = 108_000;

    private final List<GhostTrace.Sample> samples = new ArrayList<>();

    /** 记录一帧。超过上限后静默忽略。 */
    public void record(int x, int y, int pose, boolean facingLeft) {
        if (samples.size() >= MAX_FRAMES) {
            return;
        }
        samples.add(new GhostTrace.Sample(x, y, pose, facingLeft));
    }

    /** 已记录的帧数。 */
    public int frames() {
        return samples.size();
    }

    /** 冻结为不可变轨迹（拷贝当前内容，之后继续录制不影响已冻结的轨迹）。 */
    public GhostTrace toTrace() {
        return GhostTrace.of(samples);
    }
}
