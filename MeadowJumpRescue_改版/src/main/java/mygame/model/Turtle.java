package mygame.model;

/**
 * 乌龟：40×24px，受重力，沿地面或平台顶行走，速度 1，边缘或边界自动掉头。
 *
 * <p>踩踏：命中当帧 +10、计入踩死数并弹起；随后缩壳 0.25s（15 帧）只播死亡动画，
 * 期间不再参与碰撞、不再计分，也不占同屏上限；缩壳结束才标记 alive=false。</p>
 */
public class Turtle extends Enemy {

    public static final int WIDTH = 40;
    public static final int HEIGHT = 24;

    private boolean shell = false;
    private int shellFrames = 0;

    public Turtle(int x, int y, int direction) {
        super(EnemyKind.TURTLE, x, y, WIDTH, HEIGHT, 1, 6);
        setHorizontalVelocity((direction < 0 ? -1 : 1) * GameConfig.TURTLE_SPEED);
    }

    @Override
    public void update(double delta) {
        if (!spawned) {
            return; // 预警期间停在落点闪烁，不移动
        }
        if (shell) {
            // 缩壳：只播死亡动画，不移动、不参与碰撞
            shellFrames--;
            if (shellFrames <= 0) {
                alive = false;
            }
            return;
        }
        turnAtPlatformEdge();
        applyGravity();
        moveVertical(delta);
        moveHorizontal(delta);
        bounceAtWorldEdges();
    }

    @Override
    public void onStomp() {
        shell = true;
        shellFrames = GameConfig.TURTLE_SHELL_FRAMES;
        setHorizontalVelocity(0);
        vy = 0;
    }

    @Override
    public boolean isShell() {
        return shell;
    }

    @Override
    public boolean canBeStomped() {
        return !shell;
    }

    /** 缩壳剩余帧（渲染用）。 */
    public int shellFrames() {
        return shellFrames;
    }
}
