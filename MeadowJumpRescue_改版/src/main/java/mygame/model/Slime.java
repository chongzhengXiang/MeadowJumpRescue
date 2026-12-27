package mygame.model;

import java.util.Random;

/**
 * 史莱姆：28×20px，受重力、无水平位移，原地每 1.2–1.6s 起跳一次（vy=-11），落地压扁 2 帧。
 */
public class Slime extends Enemy {

    public static final int WIDTH = 28;
    public static final int HEIGHT = 20;

    private final Random random;
    private int jumpTimer;
    private int squashFrames = 0;
    private boolean wasAirborne = false;

    public Slime(int x, int y, Random random) {
        super(EnemyKind.SLIME, x, y, WIDTH, HEIGHT, 1, 6);
        this.random = random == null ? new Random() : random;
        this.vx = 0;
        this.jumpTimer = nextInterval();
    }

    @Override
    public void update(double delta) {
        if (!spawned) {
            return; // 预警期间停在落点闪烁，不移动
        }
        if (squashFrames > 0) {
            squashFrames--;
        }
        if (onGround) {
            vy = 0;
            if (wasAirborne) {
                // 刚落地：压扁 2 帧
                squashFrames = GameConfig.SLIME_SQUASH_FRAMES;
                wasAirborne = false;
            }
            if (jumpTimer > 0) {
                jumpTimer--;
            }
            if (jumpTimer <= 0) {
                vy = GameConfig.SLIME_JUMP_VELOCITY;
                onGround = false;
                wasAirborne = true;
                jumpTimer = nextInterval();
            }
        } else {
            wasAirborne = true;
            applyGravity();
        }
        moveVertical(delta);
    }

    private int nextInterval() {
        int span = GameConfig.SLIME_JUMP_MAX_FRAMES - GameConfig.SLIME_JUMP_MIN_FRAMES + 1;
        return GameConfig.SLIME_JUMP_MIN_FRAMES + random.nextInt(span);
    }

    /** 是否处于落地压扁帧。 */
    public boolean isSquashed() {
        return squashFrames > 0;
    }
}
