package mygame.model;

/**
 * 探索闯关武器（D 阶段）：短刃 / 长枪 / 短弓。
 *
 * <p>三角分工而非数值差异：短刃贴身高压（前摇短、可空中挥砍）、长枪中距控线（贯穿一条线）、
 * 短弓远程安全但耗箭（箭袋有限、仅在检查点与受伤重生时补满）。</p>
 *
 * <p>每次攻击分「前摇 → 命中帧 → 收招」三段：{@code attackFrame} 从 0 起，
 * {@code [0, startup)} 前摇、{@code [startup, startup + active)} 命中帧（近战判定生效 / 弓箭出箭），
 * 其余为收招，共 {@link #totalFrames()} 帧。判定框按朝右（相对 32×48 玩家盒）定义，
 * 朝左时关于玩家盒镜像。</p>
 */
public enum Weapon {

    /** 短刃：前摇 5 / 命中 4 / 收招 9，近战判定 {@code x+28, y+8, 48×34}，攻击中只许朝向前进 0.65×。 */
    SWORD("短刃", "近战快砍 · 每次挥砍每敌只中一次", 5, 4, 9, 0.65, 4, 0, 0),
    /** 长枪：前摇 9 / 命中 5 / 收招 12，近战判定 {@code x+30, y+16, 84×22}，贯穿整条线，水平锁 0。 */
    SPEAR("长枪", "中距突刺 · 贯穿一条线上的全部敌人", 9, 5, 12, 0.0, 12, 0, 0),
    /** 短弓：前摇 7 / 出箭 1 / 收招 10，无近战框；箭速 9px/帧、射程 420px、箭袋 12。 */
    BOW("短弓", "远程射击 · 箭袋 12 支，射程 420px", 7, 1, 10, 0.5, 0, 12, 420);

    /** 箭矢飞行速度（px/帧）。 */
    public static final int ARROW_SPEED = 9;
    /** 箭矢命中盒宽（含箭头 16px，另画 6px 拖尾）。 */
    public static final int ARROW_WIDTH = 16;
    /** 箭矢命中盒高。 */
    public static final int ARROW_HEIGHT = 6;
    /** 箭矢出生点：朝右相对玩家盒左上角 (x+34, y+20)；朝左由镜像得到 x-18。 */
    public static final int ARROW_OFFSET_Y = 20;
    /** 箭矢命中星爆停顿帧数（近战为 3 帧）。 */
    public static final int ARROW_HITSTOP_FRAMES = 2;
    /** 近战命中停顿帧数。 */
    public static final int MELEE_HITSTOP_FRAMES = 3;

    /** 近战命中矩形（世界坐标）。 */
    public record HitBox(int x, int y, int width, int height) {
    }

    private final String label;
    private final String summary;
    private final int startup;
    private final int active;
    private final int recovery;
    private final double moveFactor;
    private final int lungePixels;
    private final int quiverSize;
    private final int arrowRange;

    Weapon(String label, String summary, int startup, int active, int recovery,
           double moveFactor, int lungePixels, int quiverSize, int arrowRange) {
        this.label = label;
        this.summary = summary;
        this.startup = startup;
        this.active = active;
        this.recovery = recovery;
        this.moveFactor = moveFactor;
        this.lungePixels = lungePixels;
        this.quiverSize = quiverSize;
        this.arrowRange = arrowRange;
    }

    /** 中文名（HUD 与入口页显示）。 */
    public String label() {
        return label;
    }

    /** 一句话定位（入口页武器卡）。 */
    public String summary() {
        return summary;
    }

    /** 前摇帧数。 */
    public int startup() {
        return startup;
    }

    /** 命中帧数（短弓为出箭 1 帧）。 */
    public int active() {
        return active;
    }

    /** 收招帧数。 */
    public int recovery() {
        return recovery;
    }

    /** 一次攻击总帧数。 */
    public int totalFrames() {
        return startup + active + recovery;
    }

    /** 攻击中只许沿朝向前进的速度倍率（相对普通行走速度；长枪为 0 锁定）。 */
    public double moveFactor() {
        return moveFactor;
    }

    /** 命中帧首帧前冲像素数（朝前；0 表示不前冲）。 */
    public int lungePixels() {
        return lungePixels;
    }

    /** 箭袋容量（>0 表示远程武器，仅短弓为 12）。 */
    public int quiverSize() {
        return quiverSize;
    }

    /** 单发箭矢射程（px；近战为 0）。 */
    public int arrowRange() {
        return arrowRange;
    }

    /** 是否近战武器（短刃 / 长枪）。 */
    public boolean isMelee() {
        return quiverSize <= 0;
    }

    /** 是否远程武器（短弓）。 */
    public boolean isRanged() {
        return !isMelee();
    }

    /** {@code attackFrame} 是否处于命中帧窗口（含首尾边界判定）。 */
    public boolean isActiveFrame(int attackFrame) {
        return attackFrame >= startup && attackFrame < startup + active;
    }

    /**
     * 命中帧内的近战判定框；非近战武器、非命中帧或传空时返回 {@code null}。
     *
     * @param x           玩家碰撞盒左上角 x
     * @param y           玩家碰撞盒左上角 y
     * @param facingLeft  是否朝左（朝左时相对玩家盒镜像）
     * @param attackFrame 当前攻击帧（0 起）
     */
    public HitBox hitbox(int x, int y, boolean facingLeft, int attackFrame) {
        if (!isMelee() || !isActiveFrame(attackFrame)) {
            return null;
        }
        int dx;
        int dy;
        int w;
        int h;
        if (this == SPEAR) {
            dx = 30;
            dy = 16;
            w = 84;
            h = 22;
        } else {
            dx = 28;
            dy = 8;
            w = 48;
            h = 34;
        }
        if (facingLeft) {
            dx = Player.WIDTH - dx - w;
        }
        return new HitBox(x + dx, y + dy, w, h);
    }

    /** 攻击中沿朝向允许的移动速度（px/帧，含符号；0 表示原地锁定）。 */
    public double attackVelocity(boolean facingLeft) {
        double v = moveFactor * GameConfig.PLAYER_SPEED;
        if (v == 0) {
            return 0;
        }
        return facingLeft ? -v : v;
    }

    /** 环形切换武器（入口页 ←/→ 或 Q/E；{@code delta} 为 ±1，越界回绕）。 */
    public Weapon cycle(int delta) {
        Weapon[] all = values();
        return all[Math.floorMod(ordinal() + delta, all.length)];
    }
}
