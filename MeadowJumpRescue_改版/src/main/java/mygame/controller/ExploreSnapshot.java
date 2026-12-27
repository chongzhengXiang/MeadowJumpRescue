package mygame.controller;

import java.util.BitSet;
import java.util.List;
import mygame.model.GameState;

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
        int shakeFrames) {

    /** 检查点旗子的绘制状态。 */
    public record CheckpointView(int x, int y, int width, int height, boolean active) {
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
