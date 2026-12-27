package mygame.model;

/**
 * 石球：在固定场地内来回反弹的障碍物，只推开玩家、不扣血。
 */
public class Ball extends Sprite {

    /** 石球边长。 */
    public static final int SIZE = 28;

    /** 活动场地尺寸。 */
    private final int arenaWidth, arenaHeight;
    /** 出生状态，复位时恢复。 */
    private final int startX, startY;
    private final double startVx, startVy;
    /** 精确速度（1.8 / 2.7 等小数）与每帧取整余量；整数 vx/vy 同步为其四舍五入值。 */
    private double exactVx, exactVy;
    private double carryX = 0, carryY = 0;
    /** 配色（0xRRGGBB）。 */
    public final int tint;
    /** 警示灯闪烁计数。 */
    private int blink = 0;

    public Ball(int x, int y, double vx, double vy, int tint, int arenaWidth, int arenaHeight) {
        super(x, y, SIZE, SIZE);
        this.exactVx = vx;
        this.exactVy = vy;
        syncVelocity();
        this.tint = tint;
        this.startX = x;
        this.startY = y;
        this.startVx = vx;
        this.startVy = vy;
        this.arenaWidth = arenaWidth;
        this.arenaHeight = arenaHeight;
    }

    private void syncVelocity() {
        this.vx = (int) Math.round(exactVx);
        this.vy = (int) Math.round(exactVy);
    }

    @Override
    public void update(double delta) {
        prevY = y;
        double wx = carryX + exactVx * delta;
        int dx = (int) Math.round(wx);
        x += dx;
        carryX = wx - dx;
        double wy = carryY + exactVy * delta;
        int dy = (int) Math.round(wy);
        y += dy;
        carryY = wy - dy;
        bounceInside(arenaWidth, arenaHeight);
        blink = (blink + 1) % 60;
    }

    /** 四边反弹：越界时夹回场内，并把对应方向的速度取反。 */
    public void bounceInside(int w, int h) {
        if (x < 0) {
            x = 0;
            exactVx = Math.abs(exactVx);
            carryX = 0;
            syncVelocity();
        }
        if (x + width > w) {
            x = w - width;
            exactVx = -Math.abs(exactVx);
            carryX = 0;
            syncVelocity();
        }
        if (y < 0) {
            y = 0;
            exactVy = Math.abs(exactVy);
            carryY = 0;
            syncVelocity();
        }
        if (y + height > h) {
            y = h - height;
            exactVy = -Math.abs(exactVy);
            carryY = 0;
            syncVelocity();
        }
    }

    /**
     * 被另一个碰撞盒推开：比较两者中心点，在差距较大的轴上把速度反弹，
     * 并立刻沿该轴移出重叠。
     */
    public void bounceAwayFrom(Bounds other) {
        int dx = (x + width / 2) - (other.x() + other.width() / 2);
        int dy = (y + height / 2) - (other.y() + other.height() / 2);
        if (Math.abs(dx) > Math.abs(dy)) {
            exactVx = dx < 0 ? -Math.abs(exactVx) : Math.abs(exactVx);
            carryX = 0;
            syncVelocity();
            x += vx;
        } else {
            exactVy = dy < 0 ? -Math.abs(exactVy) : Math.abs(exactVy);
            carryY = 0;
            syncVelocity();
            y += vy;
        }
    }

    /** 复位到出生位置与初速度。 */
    public void reset() {
        x = startX;
        y = startY;
        exactVx = startVx;
        exactVy = startVy;
        carryX = 0;
        carryY = 0;
        syncVelocity();
    }

    /** 警示灯状态：每 60 帧里前 30 帧点亮。 */
    public boolean warningLightOn() {
        return blink < 30;
    }
}
