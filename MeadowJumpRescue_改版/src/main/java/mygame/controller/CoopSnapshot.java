package mygame.controller;

import java.util.List;
import mygame.model.GameState;

/**
 * 双人闯关每帧发布给界面（EDT）的只读快照：两位玩家的绘制状态、机关状态、晶石与护符、出口就位与结算结果。
 *
 * <p>与单人模式的 {@link FrameSnapshot} 相互独立，不改动既有模式与测试。</p>
 */
public record CoopSnapshot(
        int levelNumber,
        long frameIndex,
        double elapsedMs,
        int lives,
        int initialLives,
        PlayerView p1,
        PlayerView p2,
        List<CrystalView> crystals,
        /** 护符是否还在场上（未被拾取）。 */
        boolean charmOnField,
        /** 护符持有者：-1 无人持有（含已消耗），0 = 炎，1 = 霜。 */
        int charmHolder,
        int redCollected,
        int blueCollected,
        int redTotal,
        int blueTotal,
        /** 压力板按下状态位：第 j 位 = 第 j 块压力板被压住。 */
        int plateMask,
        /** 吊桥升起状态位：第 k 位 = 第 k 座吊桥已升起（可通行）。 */
        int bridgeMask,
        boolean p1AtDoor,
        boolean p2AtDoor,
        GameState.Outcome outcome,
        /** 震屏剩余帧数（只读提示）：0 = 不震屏；视图层按剩余帧数衰减振幅偏移场景。 */
        int shakeFrames,
        /** 炎（P1）的幽灵：本关最佳记录里炎在当帧的位置；null 表示无记录或已跑完。 */
        GhostView ghost1,
        /** 霜（P2）的幽灵：本关最佳记录里霜在当帧的位置；null 表示无记录或已跑完。 */
        GhostView ghost2) {

    /** 单名玩家的绘制状态（元素由下标决定：p1 = 炎，p2 = 霜）。 */
    public record PlayerView(int x, int y, int width, int height, int pose,
                             boolean facingLeft, boolean onGround,
                             boolean invincible, boolean flashOn, boolean hasCharm,
                             boolean justJumped, boolean justLanded) {
    }

    /** 场上尚未被拾取的晶石（元素 0 = 火 / 红晶石，1 = 水 / 蓝晶石）。 */
    public record CrystalView(int x, int y, int element) {
    }

    /** 幽灵（本关最佳记录）的绘制状态：只有位置 / 姿态 / 朝向，不参与任何判定。 */
    public record GhostView(int x, int y, int pose, boolean facingLeft) {
    }

    /** 按玩家下标取幽灵视图（0 = 炎，1 = 霜）；可为 null。 */
    public GhostView ghost(int index) {
        return index == 0 ? ghost1 : ghost2;
    }

    /** 按玩家下标取玩家视图（0 = 炎，1 = 霜）。 */
    public PlayerView player(int index) {
        return index == 0 ? p1 : p2;
    }

    /** 本局已拾取晶石总数。 */
    public int crystalsCollected() {
        return redCollected + blueCollected;
    }

    /** 本关晶石总数。 */
    public int crystalsTotal() {
        return redTotal + blueTotal;
    }

    /** 某元素已拾取数量（0 = 火，1 = 水）。 */
    public int collectedOf(int elementIndex) {
        return elementIndex == 0 ? redCollected : blueCollected;
    }

    /** 某元素晶石总数（0 = 火，1 = 水）。 */
    public int totalOf(int elementIndex) {
        return elementIndex == 0 ? redTotal : blueTotal;
    }

    /** 第 {@code plateIndex} 块压力板是否被压住。 */
    public boolean platePressed(int plateIndex) {
        return plateIndex >= 0 && plateIndex < 31 && ((plateMask >> plateIndex) & 1) != 0;
    }

    /** 第 {@code bridgeIndex} 座吊桥是否升起（可通行）。 */
    public boolean bridgeUp(int bridgeIndex) {
        return bridgeIndex >= 0 && bridgeIndex < 31 && ((bridgeMask >> bridgeIndex) & 1) != 0;
    }
}
