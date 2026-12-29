package mygame.model;

import java.util.List;

/**
 * 敌人抽象基类（改版）：保存所有障碍共有的状态（是否正式入场、预警剩余帧、
 * 出生时刻、速度系数、平台列表）与通用移动工具；具体行为由四个子类实现。
 *
 * <p>原阶段二的 {@code Behaviour} 枚举作废。模型层不依赖任何界面类型。</p>
 */
public abstract class Enemy extends AnimatedSprite {

    /** 是否已经正式入场（false 表示处于 0.6s 落点预警中，不参与碰撞）。 */
    public boolean spawned = false;
    /** 预警剩余帧数；0 表示无预警。 */
    public int warningFrames = 0;
    /** 出生时刻（逻辑毫秒），由控制器在排空队列时写入。 */
    public double bornAtMs = 0;
    /** 敌人种类。 */
    public final EnemyKind kind;
    /** 是否为本帧刚进入世界的预警对象（本帧不递减预警计时）。 */
    public boolean newThisFrame = false;

    /** 关卡速度系数：只乘敌人的水平移动速度。 */
    protected double speedScale = 1.0;
    /** 当前关卡的平台列表（用于边缘掉头与落地）。 */
    protected List<GameConfig.Platform> platforms = List.of();
    /** 活动世界宽度：默认 800（既有单屏模式），探索模式按关卡宽度设置。 */
    private int worldWidth = GameConfig.WORLD_WIDTH;
    /** 水平位移的小数累计器，支持 0.9 / 1.8 与 1.2 倍速这类非整数速度。 */
    private double moveCarry = 0;
    /** 精确水平速度（小数）：vx 为其四舍五入后的整数，供朝向与旧逻辑读取。 */
    protected double exactVx = 0;

    protected Enemy(EnemyKind kind, int x, int y, int width, int height, int frameCount, int ticksPerFrame) {
        super(x, y, width, height, frameCount);
        this.kind = kind;
        setTicksPerFrame(ticksPerFrame);
    }

    /** 一帧推进。 */
    @Override
    public abstract void update(double delta);

    /** 是否可被从上方踩踏击杀（刺猬为 false）。 */
    public boolean canBeStomped() {
        return kind.stompable();
    }

    /** 是否受重力（小蝙蝠为 false）。 */
    public boolean usesGravity() {
        return true;
    }

    /** 被踩中后的处理：默认直接死亡；乌龟覆写为缩壳。 */
    public void onStomp() {
        alive = false;
    }

    /**
     * 被武器命中后的处理（探索闯关 D 阶段）：默认与踩踏一致——蝙蝠 / 史莱姆 / 刺猬直接死亡
     * （刺猬从此可被武器击杀），乌龟沿用缩壳；控制器只会对已入场且未缩壳的敌人调用。
     */
    public void onHit() {
        onStomp();
    }

    /** 是否处于缩壳状态（乌龟专用，其余恒为 false）。 */
    public boolean isShell() {
        return false;
    }

    public void setPlatforms(List<GameConfig.Platform> platforms) {
        this.platforms = platforms == null ? List.of() : platforms;
    }

    /**
     * 设置活动世界宽度（探索模式宽关卡用）：边界掉头与夹取以该宽度为准。
     * 非正数时回落到默认 800，既有单屏模式无需调用。
     */
    public void setWorldWidth(int worldWidth) {
        this.worldWidth = worldWidth > 0 ? worldWidth : GameConfig.WORLD_WIDTH;
    }

    /** 当前活动世界宽度。 */
    public int worldWidth() {
        return worldWidth;
    }

    public void setSpeedScale(double speedScale) {
        this.speedScale = speedScale <= 0 ? 1.0 : speedScale;
    }

    public double getSpeedScale() {
        return speedScale;
    }

    /**
     * 写入精确水平速度（支持 1.8 / 0.9 这类小数）：同步整数 {@link #vx} 供朝向与测试读取；
     * 实际位移在 {@link #moveHorizontal(double)} 中按小数余量累计取整。
     */
    protected void setHorizontalVelocity(double v) {
        this.exactVx = v;
        this.vx = (int) Math.round(v);
        this.moveCarry = 0;
    }

    /** 水平掉头：精确速度与整数 vx 同时取反，并清空位移余量。 */
    protected void reverseHorizontal() {
        if (exactVx != 0) {
            exactVx = -exactVx;
        }
        vx = -vx;
        moveCarry = 0;
    }

    /** 面朝方向：-1 向左，1 向右（用于渲染镜像）。 */
    public int facingSign() {
        return vx < 0 ? -1 : 1;
    }

    /** 施加重力（离地且未超最大下落速度时）。 */
    protected void applyGravity() {
        if (!onGround && vy < GameConfig.MAX_FALL_SPEED) {
            vy = Math.min(GameConfig.MAX_FALL_SPEED, vy + GameConfig.GRAVITY);
        }
    }

    /** 仅做竖直位移，并在移动前定格 prevY（供平台落地判定使用）。 */
    protected void moveVertical(double delta) {
        prevY = y;
        y += (int) Math.round(vy * delta);
    }

    /**
     * 水平位移：把 {@code 精确速度 * delta * speedScale} 累加并取整移动，
     * 支持 0.9 / 1.8 基础速度与 1.2 倍速等小数而不丢余量。
     */
    protected void moveHorizontal(double delta) {
        double speed = exactVx != 0 ? exactVx : vx;
        double want = moveCarry + speed * delta * speedScale;
        int steps = (int) Math.round(want);
        if (steps != 0) {
            x += steps;
            moveCarry = want - steps;
        } else {
            moveCarry = want;
        }
    }

    /** 碰到世界左右边界时掉头并夹回世界内。 */
    protected void bounceAtWorldEdges() {
        if (x < 0) {
            x = 0;
            if (vx < 0) {
                reverseHorizontal();
            }
        }
        if (x + width > worldWidth) {
            x = worldWidth - width;
            if (vx > 0) {
                reverseHorizontal();
            }
        }
    }

    /**
     * 地面行走类障碍的边缘检测：若前脚正下方没有地面/平台顶，则掉头。
     */
    protected void turnAtPlatformEdge() {
        if (!onGround) {
            return;
        }
        int aheadX = vx > 0 ? x + width + 1 : x - 1;
        if (!Platforms.supportedPointAt(aheadX, y + height, platforms)) {
            reverseHorizontal();
        }
    }
}
