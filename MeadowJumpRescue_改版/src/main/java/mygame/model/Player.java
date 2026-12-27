package mygame.model;

/**
 * 玩家角色（改版）：继承 {@link AnimatedSprite}，碰撞盒 32×48，像素小兔贴图由 view 层绘制。
 *
 * <p>在阶段二基础上补回冲刺与下潜，新增 {@link #respawnAt(int, int)} 与无敌 / 硬直状态；
 * 模型层只保存状态，不包含任何绘制代码。</p>
 */
public class Player extends AnimatedSprite {

    /** 碰撞盒尺寸（与像素贴图高度对齐，耳朵左右各溢出 2px）。 */
    public static final int WIDTH = GameConfig.PLAYER_WIDTH;
    public static final int HEIGHT = GameConfig.PLAYER_HEIGHT;
    /** 动画帧数（兼容 AnimatedSprite；具体姿态由 {@link Pose} 决定）。 */
    public static final int FRAMES = 4;

    /** 角色姿态：待机 / 跑动 A / 跑动 B / 跳跃。 */
    public enum Pose { IDLE, RUN_A, RUN_B, JUMP }

    /** 受击后的无敌剩余帧数（>0 表示无敌，跳过敌人与石球全部判定）。 */
    public int invincibleFrames;
    /** 硬直剩余帧数（>0 时忽略移动 / 跳跃 / 冲刺 / 下潜输入）。 */
    public int stunFrames;
    /** 土狼时间剩余帧数（>0 表示刚离开地面、仍允许起跳的宽限窗口）。 */
    public int coyoteFrames;
    /** 跳跃缓冲剩余帧数（>0 表示落地前按下的跳跃仍然有效）。 */
    public int jumpBufferFrames;

    private boolean facingLeft = false;
    private Pose pose = Pose.IDLE;
    private int runTicks = 0;
    /** 复用的移动速度：冲刺 6.3，普通 4.5（保留一位小数，见 {@link GameConfig}）。 */
    private boolean sprinting = false;
    /** 精确水平速度：4.5 / 6.3 这类小数速度按帧累计取整，避免被 int vx 截断。 */
    private double preciseVx = 0;
    /** 精确水平速度取整后的余量（-0.5..0.5），下一帧继续累计。 */
    private double xCarry = 0;

    public Player(int x, int y) {
        super(x, y, WIDTH, HEIGHT, FRAMES);
        setTicksPerFrame(6);
    }

    /** 当前像素姿态（view 层按此选帧；空中恒为跳跃帧）。 */
    public Pose pose() {
        return pose;
    }

    /**
     * 写入精确水平速度（控制器步 4 调用）：同时同步整数 {@link #vx} 供朝向与旧逻辑使用；
     * 每帧实际位移由 {@link #move(double)} 按小数余量累计取整，10 帧平均正好等于设定速度。
     */
    public void setMoveVelocity(double v) {
        if (v == 0 || Math.signum(v) != Math.signum(preciseVx)) {
            xCarry = 0;
        }
        this.preciseVx = v;
        this.vx = (int) Math.round(v);
    }

    @Override
    public void move(double delta) {
        if (preciseVx != 0 && vx != 0 && Math.signum(preciseVx) == Math.signum(vx)) {
            prevY = y;
            double step = preciseVx * delta + xCarry;
            int dx = (int) Math.round(step);
            xCarry = step - dx;
            x += dx;
            y += (int) Math.round(vy * delta);
        } else {
            xCarry = 0;
            super.move(delta);
        }
    }

    @Override
    public void update(double delta) {
        // 手感计时器：站在地面时刷新土狼窗口；离地后逐帧递减；跳跃缓冲逐帧递减
        if (onGround) {
            coyoteFrames = GameConfig.COYOTE_FRAMES;
        } else if (coyoteFrames > 0) {
            coyoteFrames--;
        }
        if (jumpBufferFrames > 0) {
            jumpBufferFrames--;
        }
        // 重力：离地时竖直速度每帧 +1，封顶最大下落速度。
        if (!onGround && vy < GameConfig.MAX_FALL_SPEED) {
            vy = Math.min(GameConfig.MAX_FALL_SPEED, vy + GameConfig.GRAVITY);
        }
        // move() 会先把 prevY 定格为移动前的位置，再按速度位移。
        move(delta);
        // 朝向由水平速度决定。
        if (vx < 0) {
            facingLeft = true;
        } else if (vx > 0) {
            facingLeft = false;
        }
        // 姿态选择：空中→跳跃；地面移动→跑动 A/B 交替；静止→待机。
        if (!onGround) {
            pose = Pose.JUMP;
        } else if (vx != 0) {
            runTicks++;
            pose = ((runTicks / 6) % 2 == 0) ? Pose.RUN_A : Pose.RUN_B;
        } else {
            pose = Pose.IDLE;
            runTicks = 0;
        }
        advanceAnimation();
    }

    /**
     * 尝试起跳：仅地面或土狼窗口内可起跳（无二段跳）。
     * 起跳成功会同时清空土狼窗口与跳跃缓冲，避免同一按键被结算两次。
     */
    public boolean jump() {
        if (!onGround && coyoteFrames <= 0) {
            return false;
        }
        vy = GameConfig.JUMP_VELOCITY;
        onGround = false;
        coyoteFrames = 0;
        jumpBufferFrames = 0;
        return true;
    }

    /** 下潜：空中加速下落，竖直速度至少 12 px/帧。 */
    public void fastFall() {
        if (!onGround) {
            vy = Math.max(vy, GameConfig.FAST_FALL_SPEED);
        }
    }

    /**
     * 从脚下的单向平台（草方块）向下穿落：下移 1px 让脚底越过平台顶，
     * 本帧重力使 vy=1 继续下落；平台落地四条件中的“上一帧脚底不高于平台顶”不再成立，
     * 因此不会重新吸附。只能在地面且站在平台顶时调用；穿透后按住下键会继续穿过下面的层。
     *
     * @return true 表示已开始穿落
     */
    public boolean dropThrough(GameConfig.Platform platform) {
        if (platform == null || !onGround) {
            return false;
        }
        y = platform.y() - height + 1;
        prevY = y;
        vy = 0; // 下一帧 update 里重力 +1 → 向下落
        onGround = false;
        coyoteFrames = 0; // 主动穿落不给土狼窗口，否则等于空中多一次起跳
        return true;
    }

    /** 开启 / 关闭冲刺开关（水平速度 4.5 → 6.3 由控制器写入精确速度）。 */
    public void setSprinting(boolean v) {
        this.sprinting = v;
    }

    public boolean isSprinting() {
        return sprinting;
    }

    /** 复活 / 传送：回到出生点或指定位置并清空速度（生存模式碰敌时使用）。 */
    public void respawnAt(int newX, int newY) {
        placeAt(newX, newY);
        resetAfterRespawn(newX, newY);
    }

    /**
     * 复活 / 传送（宽世界版，探索闯关用）：坐标按给定世界宽度校验（可超过 800），
     * 其余复位逻辑与 {@link #respawnAt(int, int)} 完全一致。
     */
    public void respawnAt(int newX, int newY, int worldWidth) {
        if (newX < 0 || newX > worldWidth - width || newY < 0 || newY > GameConfig.WORLD_HEIGHT - height) {
            throw new IllegalArgumentException(
                    "position (" + newX + "," + newY + ") is outside the world width " + worldWidth);
        }
        resetAfterRespawn(newX, newY);
    }

    private void resetAfterRespawn(int newX, int newY) {
        x = newX;
        y = newY;
        prevY = newY;
        preciseVx = 0;
        xCarry = 0;
        vx = 0;
        vy = 0;
        onGround = false;
        coyoteFrames = 0;
        jumpBufferFrames = 0;
        pose = Pose.IDLE;
        runTicks = 0;
    }

    /** 受到击退时进入硬直。 */
    public void beginStun(int frames) {
        stunFrames = Math.max(stunFrames, frames);
    }

    /** 获得无敌帧（从受击当帧起算）。 */
    public void beginInvincible(int frames) {
        invincibleFrames = Math.max(invincibleFrames, frames);
    }

    public boolean isInvincible() {
        return invincibleFrames > 0;
    }

    public boolean isStunned() {
        return stunFrames > 0;
    }

    public boolean isFacingLeft() {
        return facingLeft;
    }

    public void setFacingLeft(boolean v) {
        this.facingLeft = v;
    }

    /** 闪烁相位：无敌期间角色按帧闪烁（view 层使用）。 */
    public boolean flashOn(long frameIndex) {
        return isInvincible() && ((frameIndex / 4) % 2 == 0);
    }
}
