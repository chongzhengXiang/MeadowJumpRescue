package mygame.model;

/**
 * 所有精灵（游戏对象）的抽象基类。
 *
 * <p>只保存状态与通用行为：位置、速度、尺寸、存活标志、是否落地。
 * 注意这里没有 {@code draw(Graphics2D)} —— 外观绘制归 view 层的
 * {@code SpriteRenderer}，模型层才能保持“零 Swing/AWT 依赖”。</p>
 */
public abstract class Sprite {

    /** 左上角位置。 */
    public int x, y;
    /** 速度：vx 向右为正，vy 向下为正。 */
    public int vx = 0, vy = 0;
    /** 宽高：创建后不再改变。 */
    public final int width, height;
    /** false 表示“请在帧末移除我”。 */
    public boolean alive = true;
    /** 本帧开始时的 y，用于单向平台穿越判定。 */
    public int prevY;
    /** 是否站在某个支撑面上。 */
    public boolean onGround = false;

    /** 构造器：只允许子类调用。 */
    protected Sprite(int x, int y, int width, int height) {
        if (width <= 0 || height <= 0) {
            throw new IllegalArgumentException("sprite size must be positive: " + width + "x" + height);
        }
        this.x = x;
        this.y = y;
        this.width = width;
        this.height = height;
        this.prevY = y;
    }

    /** 一帧推进：每个子类根据自己的规则实现。 */
    public abstract void update(double delta);

    /** 记录 prevY 后按速度平移，delta 为帧比例（正常帧为 1.0）。 */
    public void move(double delta) {
        prevY = y;
        x += (int) Math.round(vx * delta);
        y += (int) Math.round(vy * delta);
    }

    /** 当前碰撞盒。 */
    public Bounds bounds() {
        return new Bounds(x, y, width, height);
    }

    /** 与另一个精灵是否相交。 */
    public boolean intersects(Sprite other) {
        return bounds().intersects(other.bounds());
    }

    /** 点 (px, py) 是否落在本精灵内。 */
    public boolean contains(int px, int py) {
        return bounds().contains(px, py);
    }

    /** 传送到 (newX, newY)，并拒绝明显越界的坐标。 */
    public void placeAt(int newX, int newY) {
        if (newX < -width || newX > GameConfig.WORLD_WIDTH
                || newY < -height || newY > GameConfig.WORLD_HEIGHT) {
            throw new IllegalArgumentException(
                    "position (" + newX + "," + newY + ") is outside the world");
        }
        this.x = newX;
        this.y = newY;
        this.prevY = newY;
    }
}
