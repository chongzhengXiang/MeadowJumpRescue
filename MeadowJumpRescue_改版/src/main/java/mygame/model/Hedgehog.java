package mygame.model;

/**
 * 刺猬：32×24px，受重力，贴地滚动速度 2，边缘掉头，刺尖朝上。
 * <b>不可踩</b>：从上方踩中也算接触（不击杀、不给分）。
 */
public class Hedgehog extends Enemy {

    public static final int WIDTH = 32;
    public static final int HEIGHT = 24;

    public Hedgehog(int x, int y, int direction) {
        super(EnemyKind.HEDGEHOG, x, y, WIDTH, HEIGHT, 1, 6);
        setHorizontalVelocity((direction < 0 ? -1 : 1) * GameConfig.HEDGEHOG_SPEED);
    }

    @Override
    public void update(double delta) {
        if (!spawned) {
            return; // 预警期间停在落点闪烁，不参与移动与碰撞
        }
        turnAtPlatformEdge();
        applyGravity();
        moveVertical(delta);
        moveHorizontal(delta);
        bounceAtWorldEdges();
    }

    @Override
    public boolean canBeStomped() {
        return false;
    }
}
