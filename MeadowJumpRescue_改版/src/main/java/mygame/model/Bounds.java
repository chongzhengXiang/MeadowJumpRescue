package mygame.model;

/**
 * 不可变碰撞盒（不依赖任何图形库的矩形类型）。
 *
 * <p>用 Java 17 的 record 声明，只保存左上角坐标与宽高，不依赖 AWT，
 * 因此模型层和测试都不需要加载图形库。</p>
 */
public record Bounds(int x, int y, int width, int height) {

    /**
     * 共享至少一个像素才算相交；边界恰好相接不算（左闭右开）。
     */
    public boolean intersects(Bounds other) {
        return x < other.x + other.width
                && other.x < x + width
                && y < other.y + other.height
                && other.y < y + height;
    }

    /** 判断点 (px, py) 是否落在盒内，同样是左闭右开。 */
    public boolean contains(int px, int py) {
        return px >= x && px < x + width && py >= y && py < y + height;
    }
}
