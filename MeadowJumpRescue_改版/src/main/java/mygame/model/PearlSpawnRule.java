package mygame.model;

import java.util.Random;

/**
 * 金币生成规则：在世界范围内随机撒放金币，可注入随机种子以便精确测试。
 */
public class PearlSpawnRule {

    /** 离世界边缘的最小留白。 */
    public static final int MARGIN = 20;

    private final Random random;

    public PearlSpawnRule() {
        this.random = new Random();
    }

    /** 注入固定种子：同一个种子产生同一串位置，测试可复现。 */
    public PearlSpawnRule(long seed) {
        this.random = new Random(seed);
    }

    /** 生成下一枚金币，保证落在世界内且不贴边。 */
    public Coin nextPearl() {
        int maxX = GameConfig.WORLD_WIDTH - Coin.SIZE - 2 * MARGIN;
        int maxY = GameConfig.WORLD_HEIGHT - Coin.SIZE - 2 * MARGIN - 60;
        return new Coin(MARGIN + random.nextInt(maxX),
                MARGIN + 60 + random.nextInt(maxY));
    }
}
