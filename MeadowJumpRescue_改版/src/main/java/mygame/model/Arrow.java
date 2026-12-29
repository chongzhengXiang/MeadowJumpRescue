package mygame.model;

/**
 * 短弓射出的箭矢（只在探索闯关控制器内存在，不写入任何存档）。
 *
 * <p>每帧先按 ±9px 水平平移再扣射程；直线飞行，射程 420px 用尽、撞平台 / 地面 / 世界边界
 * 或命中第一个已入场敌人后 {@code alive=false}。命中盒见 {@link #WIDTH} / {@link #HEIGHT}。</p>
 */
public class Arrow {

    /** 命中盒宽（与 {@link Weapon#ARROW_WIDTH} 一致）。 */
    public static final int WIDTH = Weapon.ARROW_WIDTH;
    /** 命中盒高。 */
    public static final int HEIGHT = Weapon.ARROW_HEIGHT;
    /** 每帧飞行速度（px）。 */
    public static final int SPEED = Weapon.ARROW_SPEED;
    /**
     * 命中敌人时上下放宽的判定像素：箭在玩家胸口高度（y+20）平飞，贴地史莱姆顶在 y+28，
     * 放宽 4px 后地面平射也能命中史莱姆 / 刺猬 / 乌龟等矮个敌人（只放宽对敌判定，撞平台仍按 16×6）。
     */
    public static final int HIT_MARGIN_Y = 4;

    /** 命中盒左上角世界坐标。 */
    public int x;
    public int y;
    /** 是否朝左飞行（true 向左，false 向右）。 */
    public final boolean facingLeft;
    /** 剩余可飞行距离（px）；≤0 时本帧结束后失效。 */
    public int remainingRange;
    /** 是否仍在飞行（命中 / 超程 / 出界后为 false）。 */
    public boolean alive = true;

    public Arrow(int x, int y, boolean facingLeft, int maxRange) {
        this.x = x;
        this.y = y;
        this.facingLeft = facingLeft;
        this.remainingRange = Math.max(0, maxRange);
        if (remainingRange <= 0) {
            alive = false;
        }
    }

    /** 前进一帧：按朝向平移 ±{@link #SPEED}px 并扣减射程，射程用尽即失效。 */
    public void update() {
        if (!alive) {
            return;
        }
        int dx = facingLeft ? -SPEED : SPEED;
        x += dx;
        remainingRange -= Math.abs(dx);
        if (remainingRange <= 0) {
            alive = false;
        }
    }

    /** 当前水平速度（px/帧，含符号）。 */
    public int velocityX() {
        return facingLeft ? -SPEED : SPEED;
    }
}
