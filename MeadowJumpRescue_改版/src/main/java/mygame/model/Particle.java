package mygame.model;

/**
 * 粒子特效：收集金币或踩踏敌人时迸出的小颗粒。
 * 只保存位置、速度与寿命；寿命耗尽后把 {@code alive} 置为 false，由帧末统一移除。
 */
public class Particle extends Sprite {

    /** 粒子边长与最大下落速度。 */
    public static final int SIZE = 6, MAX_FALL = 7;

    /** 配色（0xRRGGBB）。 */
    public final int tint;
    /** 初始寿命，用于计算生命比例。 */
    private final int totalLife;
    /** 剩余寿命（帧）。 */
    private int life;

    public Particle(int x, int y, int vx, int vy, int life, int tint) {
        super(x, y, SIZE, SIZE);
        this.vx = vx;
        this.vy = vy;
        this.life = Math.max(1, life);
        this.totalLife = this.life;
        this.tint = tint;
    }

    @Override
    public void update(double delta) {
        move(delta);
        // 重力与水平阻力，让粒子先散开再慢慢停下。
        if (vy < MAX_FALL) {
            vy += 1;
        }
        if (vx > 0) {
            vx--;
        } else if (vx < 0) {
            vx++;
        }
        life--;
        if (life <= 0) {
            alive = false;
        }
    }

    /** 剩余寿命比例：1 表示刚出生，0 表示寿命耗尽。 */
    public float lifeRatio() {
        return Math.max(0f, (float) life / totalLife);
    }
}
