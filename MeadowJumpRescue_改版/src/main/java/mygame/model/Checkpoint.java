package mygame.model;

/**
 * 探索闯关检查点：一面立在地面（或平台）上的旗子，玩家身体碰到即自动激活。
 *
 * <p>坐标 {@code (x, y)} 为旗子包围盒左上角；{@code width / height} 为旗子碰撞盒尺寸。
 * 旗子底边 {@code y + height} 即重生时玩家脚底应站立的平面高度
 * （重生坐标 = {@code (x, y + height - Player.HEIGHT)}）。</p>
 */
public record Checkpoint(int x, int y, int width, int height) {

    /** 检查点旗子的默认碰撞盒宽高（24×56，底边贴地时 y = 540 - 56 = 484）。 */
    public static final int DEFAULT_WIDTH = 24;
    public static final int DEFAULT_HEIGHT = 56;

    public Checkpoint {
        if (width <= 0 || height <= 0) {
            throw new IllegalArgumentException("checkpoint width/height must be positive");
        }
    }

    /** 便捷构造：使用默认旗子尺寸。 */
    public Checkpoint(int x, int y) {
        this(x, y, DEFAULT_WIDTH, DEFAULT_HEIGHT);
    }
}
