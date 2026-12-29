package mygame.controller;

import java.util.concurrent.atomic.AtomicBoolean;

/**
 * 线程安全的输入采集区：界面线程（EDT）写入按住状态与边沿，控制器在每帧第 1 步
 * 把它读成 {@link FrameInput} 并清掉跳跃边沿 / 主动结算请求。
 *
 * <p>界面层只碰这个对象，不碰 {@code GameState}；控制器也只读它，不碰 Swing。</p>
 */
public final class InputState {

    private volatile boolean left;
    private volatile boolean right;
    private volatile boolean down;
    private volatile boolean sprint;
    private volatile boolean jumpHeld;
    private final AtomicBoolean jumpEdge = new AtomicBoolean(false);
    /** 攻击键（J）按住状态与按下沿：按下沿只触发一次，不连发。 */
    private volatile boolean attackHeld;
    private final AtomicBoolean attackEdge = new AtomicBoolean(false);
    private final AtomicBoolean endRequested = new AtomicBoolean(false);

    public void setLeft(boolean v) {
        left = v;
    }

    public void setRight(boolean v) {
        right = v;
    }

    public void setDown(boolean v) {
        down = v;
    }

    public void setSprint(boolean v) {
        sprint = v;
    }

    /** 跳跃键：只在“按下沿”触发一次（按住不连跳）。 */
    public void setJump(boolean held) {
        if (held && !jumpHeld) {
            jumpEdge.set(true);
        }
        jumpHeld = held;
    }

    /** 攻击键（探索闯关用）：只在“按下沿”触发一次（按住不连发）。 */
    public void setAttack(boolean held) {
        if (held && !attackHeld) {
            attackEdge.set(true);
        }
        attackHeld = held;
    }

    /** 读出并清掉攻击按下沿（探索控制器每帧第 1 步调用；不影响其它模式的 FrameInput）。 */
    public boolean takeAttack() {
        return attackEdge.getAndSet(false);
    }

    /** 主动结算请求（无限模式 Esc / 关卡达标时 Enter 或 Esc）。 */
    public void requestEnd() {
        endRequested.set(true);
    }

    /** 清空所有按住状态与边沿（离开一局或开局时调用）。 */
    public void clear() {
        left = false;
        right = false;
        down = false;
        sprint = false;
        jumpHeld = false;
        jumpEdge.set(false);
        attackHeld = false;
        attackEdge.set(false);
        endRequested.set(false);
    }

    /** 读出并清掉跳跃边沿 / 主动结算请求。 */
    public FrameInput snapshot() {
        return new FrameInput(left, right, jumpEdge.getAndSet(false), down, sprint,
                endRequested.getAndSet(false));
    }
}
