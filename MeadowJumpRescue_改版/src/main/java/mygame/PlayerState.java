/*
 * ============================================================
 *  PlayerState.java —— 玩家的运动模型（游戏的全部“物理”）
 * ------------------------------------------------------------
 *  这个类只管数学：玩家在哪(x, y)、速度多少(vx, vy)、有没有站在地上。
 *  它刻意不导入任何 Swing/AWT 界面类，所以不需要窗口也能用 JUnit 测试。
 *
 *  【先记住坐标系的约定】非常重要：
 *  - 原点 (0, 0) 在窗口的左上角；
 *  - x 往右变大，y 往下变大（越往上 y 越小）；
 *  - x、y 记录的是方块“左上角”的位置，不是中心；
 *  - 方块宽 width、高 height，所以底边（脚底）的 y 坐标是 y + height。
 * ============================================================
 */

// 声明包名，与文件夹 src/main/java/mygame 对应。
package mygame;

/**
 * 玩家的运动模型：位置、速度与固定步长积分。
 *
 * 刻意不导入任何 Swing/AWT 类型，因此可以在无窗口环境下用 JUnit 直接测试。
 * 第一次任务的阶段一只需要"能移动、能跳、不出界"，本类即为该阶段的核心逻辑；
 * 后续阶段可把它扩展或替换为 GameState 中的玩家实体。
 *
 * 【白话】“固定步长积分”= 每一帧都用同样的公式更新一次位置和速度，
 * 一帧接一帧算下去，运动就自然了。
 */
public final class PlayerState {

    // ========== 常量区：所有固定的数值都集中写在这里 ==========
    // public static final 的意思是：公开的、全类共用的、不能修改的常量。
    // 把数字写成常量而不是散落在代码里，以后想调整只需改这一处。

    /** 世界（窗口）宽度：800 像素 */
    public static final int WORLD_WIDTH = 800;
    /** 世界（窗口）高度：600 像素 */
    public static final int WORLD_HEIGHT = 600;
    /** 地面顶部的 y 坐标。y=540 以上是空气，以下（540~600）是地面 */
    public static final int GROUND_TOP = 540;

    /** 重力：每一帧给竖直速度增加 1（像素/帧） */
    public static final double GRAVITY = 1.0;
    /** 最大下落速度：竖直速度最多加到 15，防止下坠过快穿过地面 */
    public static final double MAX_FALL_SPEED = 15.0;
    /** 起跳初速度：-15。负号表示向上（因为 y 向下为正，向上就是负数） */
    public static final double JUMP_VELOCITY = -15.0;
    /** 普通水平移动速度：每帧 4 像素 */
    public static final double MOVE_SPEED = 4.0;
    /** 冲刺水平速度：每帧 7 像素 */
    public static final double SPRINT_SPEED = 7.0;
    /** 加速下潜时的下落速度：至少以每帧 12 像素向下 */
    public static final double FAST_FALL_SPEED = 12.0;

    // ========== 实例字段：每个玩家对象都各自保存一份的状态 ==========

    // 方块宽高：构造时传入，之后不再改变，所以用 final。
    private final int width;
    private final int height;

    // 位置：用 double（小数）保存，算起来更平滑；绘制时再转成整数像素。
    private double x;
    private double y;

    // 速度：vx 是水平速度（正数向右、负数向左），vy 是竖直速度（正数向下、负数向上）。
    private double vx;
    private double vy;

    // 是否站在地面上。一开始 true 表示站在地上。
    private boolean onGround = true;

    // 是否处于冲刺状态。
    private boolean sprint;

    /**
     * 构造器：创建一个指定宽高的玩家，并把它放在“水平居中、脚底贴地”的位置。
     *
     * @param width  玩家宽度
     * @param height 玩家高度
     */
    public PlayerState(int width, int height) {
        // this.width 指字段，width 指参数，用 this 区分。
        this.width = width;
        this.height = height;

        // 水平居中：世界的宽度减去玩家宽度，再除以 2。
        // 除以 2.0 是为了得到小数结果，例如 (800 - 32) / 2.0 = 384。
        this.x = (WORLD_WIDTH - width) / 2.0;

        // 脚底贴地：让方块底边正好落在 GROUND_TOP 上。
        // 因为 y 是方块“顶部”的坐标，所以要减去自身高度：540 - 48 = 492。
        this.y = GROUND_TOP - height;
    }

    // ========== 改变水平速度的方法 ==========
    // 注意：这些方法只改速度，不直接改位置；位置统一由 step() 去算。

    /** 向左走。根据是否冲刺选择对应的速度，负号表示向左。 */
    public void moveLeft() {
        // 三元运算符：条件 ? 成立时的值 : 不成立时的值
        // 这里意思是：sprint 为真用 -SPRINT_SPEED，否则用 -MOVE_SPEED。
        vx = sprint ? -SPRINT_SPEED : -MOVE_SPEED;
    }

    /** 向右走。根据是否冲刺选择对应的速度。 */
    public void moveRight() {
        vx = sprint ? SPRINT_SPEED : MOVE_SPEED;
    }

    /** 停止水平移动：水平速度归零。 */
    public void stopHorizontal() {
        vx = 0;
    }

    /**
     * 打开或关闭冲刺开关。
     * 注意：它只改开关，不会立刻改变当前速度，
     * 所以调用方还要再调一次 moveLeft()/moveRight() 或 refreshMotion() 才会生效。
     */
    public void sprint(boolean value) {
        sprint = value;
    }

    // ========== 跳跃与下潜 ==========

    /** 只有在地面上才能起跳；跳跃设置负初速，而不是直接改坐标。 */
    public void jump() {
        // if (onGround) 防止玩家在空中连续按空格“二段跳”。
        if (onGround) {
            // 把竖直速度设成 -15（向上），之后每帧重力会让它慢慢变小（-14、-13……），
            // 于是玩家先上升、再减速、再下落，形成自然的抛物线。
            vy = JUMP_VELOCITY;
            // 立刻标记为离开地面，防止同一帧或下一帧又被当成在地面。
            onGround = false;
        }
    }

    /** 空中按下"下潜"键时加速下落。 */
    public void fastFall() {
        // 只有不在地面上时才生效：站在地上按 ↓ 不应该有任何效果。
        if (!onGround) {
            // Math.max(vy, 12) 取两者中较大的一个：保证下落速度“至少”是 12。
            // 之所以不用 vy = 12 直接赋值，是因为如果玩家本来下落得比 12 更快，
            // 直接赋值反而会让他变慢，不合理。
            vy = Math.max(vy, FAST_FALL_SPEED);
        }
    }

    // ========== 每帧的物理推进 ==========

    /** 推进一个固定步长，并把结果夹在世界边界内。 */
    public void step() {
        // 第 1 步：施加重力。竖直速度每帧加 1，但最大不超过 15。
        // Math.min(a, b) 取两者中较小的一个，相当于给下落速度设上限。
        vy = Math.min(vy + GRAVITY, MAX_FALL_SPEED);

        // 第 2 步：用当前速度移动位置（最简单的欧拉积分）。
        x += vx;
        y += vy;

        // 第 3 步：判断有没有碰到地面。
        // 脚底 y 坐标 = y + height；只要它大于等于地面顶部 GROUND_TOP，就算落地。
        if (y + height >= GROUND_TOP) {
            // 把方块底边正好贴到地面上，防止陷进去。
            y = GROUND_TOP - height;
            // 落地后竖直速度清零，否则下一帧还会继续往下。
            vy = 0;
            // 标记为在地面上。
            onGround = true;
        } else {
            // 没碰到地面，说明人在空中。
            onGround = false;
        }

        // 第 4 步：最后做一次四周边界兜底，保证无论怎么动都不会出界。
        clamp();
    }

    /**
     * 把玩家位置限制在世界范围内（边界约束）。
     * 方法是 private，因为它是内部实现细节，外面不需要也不能直接调用。
     */
    private void clamp() {
        // 左边界：x 不能小于 0。
        if (x < 0) {
            x = 0;
        }
        // 右边界：方块右边缘不能超过世界宽度。
        // 因为 x 是方块左边的位置，所以最大允许的 x 是 WORLD_WIDTH - width。
        if (x > WORLD_WIDTH - width) {
            x = WORLD_WIDTH - width;
        }
        // 上边界：y 不能小于 0（不能冲出窗口顶部）。
        if (y < 0) {
            y = 0;
            // 如果此时正向上飞（vy < 0），把速度也清零，
            // 否则下一帧还会继续往上顶，方块会“粘”在天花板上。
            if (vy < 0) {
                vy = 0;
            }
        }
        // 下边界兜底：脚底不能超过地面（和 step() 里的判断重复，是为了更保险）。
        if (y + height > GROUND_TOP) {
            y = GROUND_TOP - height;
            vy = 0;
            onGround = true;
        }
    }

    // ========== 只读查询方法（getter） ==========
    // 外部只能“读”这些值，不能直接修改；所有修改都必须走上面那些方法，
    // 这样状态变化都经过物理规则校验。这就是“封装”的价值。

    /** 玩家左上角的 x 坐标 */
    public double x() { return x; }
    /** 玩家左上角的 y 坐标 */
    public double y() { return y; }
    /** 水平速度 */
    public double vx() { return vx; }
    /** 竖直速度 */
    public double vy() { return vy; }
    /** 玩家宽度 */
    public int width() { return width; }
    /** 玩家高度 */
    public int height() { return height; }
    /** 是否站在地面上 */
    public boolean onGround() { return onGround; }
}
