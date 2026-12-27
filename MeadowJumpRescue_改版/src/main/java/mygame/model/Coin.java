package mygame.model;

import java.util.concurrent.atomic.AtomicInteger;

/**
 * 金币（珍珠）：玩家收集的目标。
 *
 * <p>金币是静止的精灵，只在被 {@link GameState#collectPearl(Coin)} 收集时
 * 标记 {@code alive = false}；是否高亮由鼠标悬停状态决定。</p>
 */
public class Coin extends Sprite {

    /** 金币边长。 */
    public static final int SIZE = 36;

    /** 自增 id 生成器，便于日志与调试时区分不同金币。 */
    private static final AtomicInteger NEXT_ID = new AtomicInteger(1);

    /** 本金币的唯一编号。 */
    public final int id = NEXT_ID.getAndIncrement();

    /** 鼠标悬停高亮标志。 */
    private boolean highlighted = false;

    public Coin(int x, int y) {
        super(x, y, SIZE, SIZE);
    }

    /** 金币不移动，每帧无需做任何事。 */
    @Override
    public void update(double delta) {
        // 金币静止。
    }

    public void setHighlighted(boolean v) {
        this.highlighted = v;
    }

    public boolean isHighlighted() {
        return highlighted;
    }
}
