package mygame.controller;

import java.util.List;
import mygame.model.EnemyKind;
import mygame.model.GameMode;
import mygame.model.GameState;
import mygame.model.StageGoal;

/**
 * 每帧末发布的只读快照（步 10）：界面（EDT）只读它来重绘，
 * 不直接接触模型对象，也不依赖任何可变共享状态。
 */
public record FrameSnapshot(
        GameMode mode,
        int stageNumber,
        String stageName,
        StageGoal goal,
        int goalCount,
        long frameIndex,
        PlayerView player,
        List<CoinView> coins,
        List<EnemyView> enemies,
        List<BallView> balls,
        List<ParticleView> particles,
        int score,
        int coinsCollected,
        int stomps,
        int lives,
        double remainingMs,
        double elapsedMs,
        boolean targetReached,
        GameState.Outcome outcome,
        /** 本帧是否成功起跳（供视图层放起跳音效；只读提示，不参与任何玩法逻辑）。 */
        boolean justJumped,
        /** 本帧是否从空中落到地面 / 平台（带一定下落速度才算，供视图层放落地音效）。 */
        boolean justLanded,
        /**
         * 本局场景随机种子（视图层选场景用，只读）：关卡模式恒为 0（按关号固定场景），
         * 其他模式在每局开始时抽一次，同一局内所有帧与结算浮层都取同一个场景。
         */
        int sceneSeed,
        /**
         * 震屏剩余帧数（只读提示，不参与任何玩法判定）：0 = 不震屏；
         * 视图层按剩余帧数线性衰减振幅并偏移场景绘制，HUD 不随之偏移。
         */
        int shakeFrames,
        /** 幽灵回放：上一局最佳记录在当帧的位置；null 表示当前帧没有幽灵（无历史记录或幽灵已跑完）。 */
        GhostView ghost) {

    /** 玩家绘制状态。 */
    public record PlayerView(int x, int y, int width, int height, int pose,
                             boolean facingLeft, boolean onGround,
                             boolean invincible, boolean stunned, boolean flashOn) {
    }

    /** 幽灵（上一局最佳记录）的绘制状态：只有位置 / 姿态 / 朝向，没有血量与无敌等玩法状态。 */
    public record GhostView(int x, int y, int pose, boolean facingLeft) {
    }

    /** 场上的金币（未拾取）。 */
    public record CoinView(int x, int y) {
    }

    /** 场上的障碍（含预警中的）。 */
    public record EnemyView(EnemyKind kind, int x, int y, int width, int height,
                            int frame, boolean spawned, boolean shell,
                            boolean facingLeft, int warningFrames) {
    }

    /** 石球。 */
    public record BallView(int x, int y) {
    }

    /** 粒子（仅保留通道，本版不新增粒子反馈）。 */
    public record ParticleView(int x, int y, int tint, float lifeRatio) {
    }
}
