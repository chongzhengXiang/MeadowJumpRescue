package mygame.model;

import java.util.List;

/**
 * 探索闯关关卡表（静态）：A 阶段只注册第 1 关「林间小道」试跑关（2 屏 = 1600px）。
 *
 * <p>与现有 {@link LevelCatalog}（单人 5 关）和 {@link CoopCatalog}（双人 10 关）完全独立，
 * 后续扩展关卡时在本类追加并同步 {@link #LEVEL_COUNT}。</p>
 */
public final class ExploreCatalog {

    /** 关卡总数（A 阶段：1 关试跑）。 */
    public static final int LEVEL_COUNT = 1;

    private static final List<ExploreLevel> LEVELS = List.of(buildLevel1());

    private ExploreCatalog() {
        throw new AssertionError("ExploreCatalog is a static table");
    }

    /** 第 {@code number} 关（1 起始）。 */
    public static ExploreLevel level(int number) {
        if (number < 1 || number > LEVEL_COUNT) {
            throw new IllegalArgumentException("explore level out of range: " + number);
        }
        return LEVELS.get(number - 1);
    }

    /** 全部关卡（按编号升序）。 */
    public static List<ExploreLevel> all() {
        return LEVELS;
    }

    /**
     * 第 1 关「林间小道」：2 屏宽（1600px），第一屏以乌龟与平台跳跃热身，
     * 第二屏起点设检查点，后半段混入蝙蝠与史莱姆，终点旗在最右侧。
     */
    private static ExploreLevel buildLevel1() {
        int groundTop = GameConfig.GROUND_TOP;
        List<GameConfig.Platform> platforms = List.of(
                new GameConfig.Platform(120, 450, 160, 16),
                new GameConfig.Platform(340, 410, 150, 16),
                new GameConfig.Platform(560, 450, 160, 16),
                new GameConfig.Platform(800, 430, 170, 16),
                new GameConfig.Platform(1020, 380, 160, 16),
                new GameConfig.Platform(1240, 430, 160, 16),
                new GameConfig.Platform(1440, 390, 130, 16));
        // 检查点立在地面上（底边 = 地面顶 540）
        List<Checkpoint> checkpoints = List.of(
                new Checkpoint(830, groundTop - Checkpoint.DEFAULT_HEIGHT));
        List<ExploreLevel.Section> sections = List.of(
                new ExploreLevel.Section(0, List.of(
                        new ExploreLevel.EnemySpawn(EnemyKind.TURTLE, 420, groundTop - Turtle.HEIGHT, -1))),
                new ExploreLevel.Section(700, List.of(
                        new ExploreLevel.EnemySpawn(EnemyKind.TURTLE, 900, groundTop - Turtle.HEIGHT, -1),
                        new ExploreLevel.EnemySpawn(EnemyKind.BAT, 1080, 470, 1))),
                new ExploreLevel.Section(1200, List.of(
                        new ExploreLevel.EnemySpawn(EnemyKind.SLIME, 1300, groundTop - Slime.HEIGHT, 1),
                        new ExploreLevel.EnemySpawn(EnemyKind.BAT, 1460, 460, -1))));
        List<ExploreLevel.CoinSpot> coins = List.of(
                new ExploreLevel.CoinSpot(160, 414),
                new ExploreLevel.CoinSpot(390, 374),
                new ExploreLevel.CoinSpot(620, 414),
                new ExploreLevel.CoinSpot(250, 504),
                new ExploreLevel.CoinSpot(850, 394),
                new ExploreLevel.CoinSpot(1060, 344),
                new ExploreLevel.CoinSpot(1300, 394),
                new ExploreLevel.CoinSpot(960, 504),
                new ExploreLevel.CoinSpot(1150, 504),
                new ExploreLevel.CoinSpot(1480, 354));
        return new ExploreLevel(
                1, "林间小道", 1600, 0,
                60, groundTop - Player.HEIGHT,
                platforms, checkpoints, sections, coins, List.of(),
                1520, groundTop - ExploreLevel.GOAL_HEIGHT, 40.0);
    }
}
