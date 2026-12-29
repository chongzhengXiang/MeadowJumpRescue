package mygame.model;

import java.util.List;

/**
 * 探索闯关关卡表（静态）：第 1 关「林间小道」（2 屏 = 1600px）、第 2 关「萤沼藤径」（3 屏 = 2560px）
 * 与第 3 关「赤暮棘门」（4 屏 = 3200px）。
 *
 * <p>与现有 {@link LevelCatalog}（单人 5 关）和 {@link CoopCatalog}（双人 10 关）完全独立；
 * 选关页、存档、进度与结算均按 {@link #LEVEL_COUNT} 作多关数据驱动，后续加关在本类追加并
 * 同步 {@link #LEVEL_COUNT} 即可（第 4 关起选关页需改两行 / 分页）。</p>
 */
public final class ExploreCatalog {

    /** 关卡总数（C1：1 关 → C2：2 关 → C3：3 关）。 */
    public static final int LEVEL_COUNT = 3;
    /** 每关满分星数：过关 1★ + 用时达标 1★ + 集齐晶石 1★。 */
    public static final int STARS_PER_LEVEL = 3;
    /** 全部关卡满星总数（= 关卡数 × 每关 3★；C3 为 9）。 */
    public static final int MAX_STARS = LEVEL_COUNT * STARS_PER_LEVEL;

    private static final List<ExploreLevel> LEVELS = List.of(buildLevel1(), buildLevel2(), buildLevel3());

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
     *
     * <p>轻量探索元素（A 阶段）：3 颗晶石藏在平台上方的高处（需要额外起跳）；
     * 一把钥匙放在 (1020,380) 高台右端，拿到后打开 (1180,240,48×300) 的藤蔓闸门，
     * 否则主线被闸门挡住（闸门高 300px，超出跳跃高度，无法绕过）。</p>
     *
     * <p>房间块（路线 1）：整关按 160 格对齐切成 3 块——「林间入口」[0,640)、
     * 「藤蔓高台」[640,1280)、「终点林地」[1280,1600)，走进去整块点亮小地图。</p>
     *
     * <p>评价（C1）：过关 1★；通关用时 ≤ 22.0 秒再 +1★；集齐 3 颗晶石再 +1★。</p>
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
        // 支线晶石：悬浮在平台上方，需要原地起跳才够得到（不影响主线通行）
        List<ExploreLevel.CoinSpot> pearls = List.of(
                new ExploreLevel.CoinSpot(204, 380),
                new ExploreLevel.CoinSpot(412, 340),
                new ExploreLevel.CoinSpot(1506, 290));
        // 钥匙放在 (1020,380) 高台右端（需经 800,430 平台跳上去）
        List<ExploreLevel.KeySpot> keys = List.of(new ExploreLevel.KeySpot(1136, 352));
        // 藤蔓闸门立在 (1020,380) 高台右缘与 (1240,430) 平台之间，底边贴地
        List<ExploreLevel.KeyGate> gates = List.of(new ExploreLevel.KeyGate(1180, 240, 48, 300));
        // 房间块（路线 1）：与刷怪区段、检查点、闸门位置对齐，整高、对齐 160 格、首尾相接铺满 1600
        List<ExploreLevel.Room> rooms = List.of(
                new ExploreLevel.Room(0, 640, "林间入口"),
                new ExploreLevel.Room(640, 640, "藤蔓高台"),
                new ExploreLevel.Room(1280, 320, "终点林地"));
        return new ExploreLevel(
                1, "林间小道", 1600, 0,
                60, groundTop - Player.HEIGHT,
                platforms, checkpoints, sections, coins, pearls,
                1520, groundTop - ExploreLevel.GOAL_HEIGHT, 22.0,
                keys, gates, rooms);
    }

    /**
     * 第 2 关「萤沼藤径」（C2）：3 屏宽（2560px），4 个 640px 房间块，萤沼秘境主题。
     * 本关不设钥匙 / 闸门，主题机制是**可破坏藤蔓墙**：两面墙横在主线地面路上（高 300px 不可跳过），
     * 任何武器命中墙即扣 1 hp，墙 1 两击、墙 2 三击破开；破开后整面消失、本局不再恢复。
     *
     * <p>房间块（各 640，对齐 160 格）：苔荫入口 [0,640) / 倒木栈道 [640,1280) /
     * 藤墙深谷 [1280,1920) / 萤火圣坛 [1920,2560)。</p>
     *
     * <p>检查点 2 个：x=700（墙 1 之前）、x=1800（墙 1 之后、墙 2 之前）；从 cp2 重开时墙 1 默认已破。
     * 3 颗晶石在各平台上方（高差 50px，起跳可得）；16 枚金币铺在平台顶与地面；8 只敌人按 7 个区段分布。</p>
     *
     * <p>评价：过关 1★；通关用时 ≤ 40.0 秒再 +1★；集齐 3 颗晶石再 +1★。</p>
     */
    private static ExploreLevel buildLevel2() {
        int groundTop = GameConfig.GROUND_TOP;
        List<GameConfig.Platform> platforms = List.of(
                // 房间 1 苔荫入口
                new GameConfig.Platform(150, 450, 150, 16),
                new GameConfig.Platform(360, 410, 140, 16),
                new GameConfig.Platform(560, 450, 150, 16),
                // 房间 2 倒木栈道
                new GameConfig.Platform(760, 440, 150, 16),
                new GameConfig.Platform(980, 395, 150, 16),
                new GameConfig.Platform(1180, 440, 150, 16),
                // 房间 3 藤墙深谷（墙 1 在 1640）
                new GameConfig.Platform(1310, 450, 140, 16),
                new GameConfig.Platform(1500, 410, 130, 16),
                new GameConfig.Platform(1720, 440, 150, 16),
                new GameConfig.Platform(1910, 400, 140, 16),
                // 房间 4 萤火圣坛（墙 2 在 2140）
                new GameConfig.Platform(2200, 440, 140, 16),
                new GameConfig.Platform(2360, 400, 120, 16));
        List<Checkpoint> checkpoints = List.of(
                new Checkpoint(700, groundTop - Checkpoint.DEFAULT_HEIGHT),
                new Checkpoint(1800, groundTop - Checkpoint.DEFAULT_HEIGHT));
        List<ExploreLevel.Section> sections = List.of(
                new ExploreLevel.Section(0, List.of(
                        new ExploreLevel.EnemySpawn(EnemyKind.SLIME, 280, groundTop - Slime.HEIGHT, 1))),
                new ExploreLevel.Section(380, List.of(
                        new ExploreLevel.EnemySpawn(EnemyKind.BAT, 520, 460, -1))),
                new ExploreLevel.Section(640, List.of(
                        new ExploreLevel.EnemySpawn(EnemyKind.TURTLE, 880, groundTop - Turtle.HEIGHT, -1))),
                new ExploreLevel.Section(1040, List.of(
                        new ExploreLevel.EnemySpawn(EnemyKind.BAT, 1150, 460, 1))),
                new ExploreLevel.Section(1280, List.of(
                        new ExploreLevel.EnemySpawn(EnemyKind.SLIME, 1360, groundTop - Slime.HEIGHT, -1),
                        new ExploreLevel.EnemySpawn(EnemyKind.BAT, 1420, 470, 1))),
                new ExploreLevel.Section(1780, List.of(
                        new ExploreLevel.EnemySpawn(EnemyKind.TURTLE, 1880, groundTop - Turtle.HEIGHT, 1))),
                new ExploreLevel.Section(2200, List.of(
                        new ExploreLevel.EnemySpawn(EnemyKind.SLIME, 2300, groundTop - Slime.HEIGHT, -1))));
        List<ExploreLevel.CoinSpot> coins = List.of(
                // 房间 1
                new ExploreLevel.CoinSpot(180, 414),
                new ExploreLevel.CoinSpot(400, 374),
                new ExploreLevel.CoinSpot(600, 414),
                new ExploreLevel.CoinSpot(240, 504),
                // 房间 2
                new ExploreLevel.CoinSpot(790, 404),
                new ExploreLevel.CoinSpot(1010, 359),
                new ExploreLevel.CoinSpot(1210, 404),
                new ExploreLevel.CoinSpot(940, 504),
                // 房间 3
                new ExploreLevel.CoinSpot(1340, 414),
                new ExploreLevel.CoinSpot(1540, 374),
                new ExploreLevel.CoinSpot(1750, 404),
                new ExploreLevel.CoinSpot(1830, 504),
                // 房间 4
                new ExploreLevel.CoinSpot(2000, 504),
                new ExploreLevel.CoinSpot(2240, 404),
                new ExploreLevel.CoinSpot(2290, 504),
                new ExploreLevel.CoinSpot(2400, 364));
        // 3 颗晶石：各在平台顶上方 50px（起跳可得）
        List<ExploreLevel.CoinSpot> pearls = List.of(
                new ExploreLevel.CoinSpot(410, 340),
                new ExploreLevel.CoinSpot(1580, 340),
                new ExploreLevel.CoinSpot(2405, 330));
        // 可破坏藤蔓墙：墙 1 两击（房间 3 中段），墙 2 三击（房间 4 中段），都立在地面、高 300px 不可跳过
        List<ExploreLevel.BreakWall> walls = List.of(
                new ExploreLevel.BreakWall(1640, 240, 48, 300, 2),
                new ExploreLevel.BreakWall(2140, 240, 48, 300, 3));
        List<ExploreLevel.Room> rooms = List.of(
                new ExploreLevel.Room(0, 640, "苔荫入口"),
                new ExploreLevel.Room(640, 640, "倒木栈道"),
                new ExploreLevel.Room(1280, 640, "藤墙深谷"),
                new ExploreLevel.Room(1920, 640, "萤火圣坛"));
        return new ExploreLevel(
                2, "萤沼藤径", 2560, 2,
                60, groundTop - Player.HEIGHT,
                platforms, checkpoints, sections, coins, pearls,
                2490, groundTop - ExploreLevel.GOAL_HEIGHT, 40.0,
                List.of(), List.of(), rooms, walls);
    }

    /**
     * 第 3 关「赤暮棘门」（C3）：4 屏宽（3200px），赤暮荆棘主题（下标 3），5 个 640px 房间块。
     * 本关不设钥匙 / 闸门 / 藤蔓墙，主题机制是**踩板限时藤门**：踩上压力板把对应棘门打开
     * 3.0 秒（踩住持续刷新），门关时横向阻挡、高 300px 不可跳过；状态是本局瞬时状态、不写存档。
     *
     * <p>房间块：霞光草坡 [0,640) / 棘门初试 [640,1280) / 刺藤峡谷 [1280,1920) /
     * 赤霞高台 [1920,2560) / 暮棘祭坛 [2560,3200)。</p>
     *
     * <p>检查点 3 个：x=680（门 1 之前）、x=1340（门 1 之后）、x=2600（门 2 之前）。
     * 两组板门：板 (1050,532,64×8) → 门 (1210,240,48×300, 3000ms)；
     * 板 (2700,532,64×8) → 门 (2880,240,48×300, 3000ms)。
     * 15 块平台（最高顶 360，全部高于门顶 + 跳跃上限）、12 只敌人 12 个区段、20 枚金币、
     * 3 颗晶石分别在 P2 / P8 / P15 上方（第 3 颗在门 2 之后）。</p>
     *
     * <p>评价：过关 1★；通关用时 ≤ 52.0 秒再 +1★；集齐 3 颗晶石再 +1★。</p>
     */
    private static ExploreLevel buildLevel3() {
        int groundTop = GameConfig.GROUND_TOP;
        List<GameConfig.Platform> platforms = List.of(
                // 房间 1 霞光草坡
                new GameConfig.Platform(150, 450, 150, 16),
                new GameConfig.Platform(360, 410, 140, 16),
                new GameConfig.Platform(520, 445, 120, 16),
                // 房间 2 棘门初试（门 1 在 1210）
                new GameConfig.Platform(720, 440, 140, 16),
                new GameConfig.Platform(920, 395, 130, 16),
                new GameConfig.Platform(1080, 445, 110, 16),
                // 房间 3 刺藤峡谷
                new GameConfig.Platform(1400, 440, 140, 16),
                new GameConfig.Platform(1600, 400, 130, 16),
                new GameConfig.Platform(1780, 445, 130, 16),
                // 房间 4 赤霞高台（三段阶梯，P12 为全关最高平台）
                new GameConfig.Platform(1980, 440, 130, 16),
                new GameConfig.Platform(2180, 395, 120, 16),
                new GameConfig.Platform(2360, 360, 130, 16),
                new GameConfig.Platform(2320, 455, 120, 16),
                // 房间 5 暮棘祭坛（门 2 在 2880，门后两段平台放第 3 颗晶石）
                new GameConfig.Platform(2940, 445, 110, 16),
                new GameConfig.Platform(3050, 395, 80, 16));
        List<Checkpoint> checkpoints = List.of(
                new Checkpoint(680, groundTop - Checkpoint.DEFAULT_HEIGHT),
                new Checkpoint(1340, groundTop - Checkpoint.DEFAULT_HEIGHT),
                new Checkpoint(2600, groundTop - Checkpoint.DEFAULT_HEIGHT));
        List<ExploreLevel.Section> sections = List.of(
                new ExploreLevel.Section(0, List.of(
                        new ExploreLevel.EnemySpawn(EnemyKind.SLIME, 260, groundTop - Slime.HEIGHT, 1))),
                new ExploreLevel.Section(400, List.of(
                        new ExploreLevel.EnemySpawn(EnemyKind.BAT, 470, 460, -1))),
                new ExploreLevel.Section(640, List.of(
                        new ExploreLevel.EnemySpawn(EnemyKind.SLIME, 780, groundTop - Slime.HEIGHT, 1))),
                new ExploreLevel.Section(1000, List.of(
                        new ExploreLevel.EnemySpawn(EnemyKind.BAT, 1020, 460, -1))),
                new ExploreLevel.Section(1280, List.of(
                        new ExploreLevel.EnemySpawn(EnemyKind.BAT, 1460, 460, 1))),
                new ExploreLevel.Section(1480, List.of(
                        new ExploreLevel.EnemySpawn(EnemyKind.SLIME, 1570, groundTop - Slime.HEIGHT, -1))),
                new ExploreLevel.Section(1700, List.of(
                        new ExploreLevel.EnemySpawn(EnemyKind.TURTLE, 1840, groundTop - Turtle.HEIGHT, 1))),
                new ExploreLevel.Section(1920, List.of(
                        new ExploreLevel.EnemySpawn(EnemyKind.SLIME, 2080, groundTop - Slime.HEIGHT, 1))),
                new ExploreLevel.Section(2150, List.of(
                        new ExploreLevel.EnemySpawn(EnemyKind.BAT, 2260, 470, -1))),
                new ExploreLevel.Section(2380, List.of(
                        new ExploreLevel.EnemySpawn(EnemyKind.SLIME, 2440, groundTop - Slime.HEIGHT, -1))),
                new ExploreLevel.Section(2560, List.of(
                        new ExploreLevel.EnemySpawn(EnemyKind.BAT, 2800, 465, -1))),
                new ExploreLevel.Section(2940, List.of(
                        new ExploreLevel.EnemySpawn(EnemyKind.SLIME, 2990, groundTop - Slime.HEIGHT, 1))));
        List<ExploreLevel.CoinSpot> coins = List.of(
                // 房间 1
                new ExploreLevel.CoinSpot(180, 414),
                new ExploreLevel.CoinSpot(400, 374),
                new ExploreLevel.CoinSpot(560, 409),
                new ExploreLevel.CoinSpot(260, 504),
                // 房间 2
                new ExploreLevel.CoinSpot(750, 404),
                new ExploreLevel.CoinSpot(950, 359),
                new ExploreLevel.CoinSpot(1100, 409),
                new ExploreLevel.CoinSpot(880, 504),
                // 房间 3
                new ExploreLevel.CoinSpot(1430, 404),
                new ExploreLevel.CoinSpot(1630, 364),
                new ExploreLevel.CoinSpot(1810, 409),
                new ExploreLevel.CoinSpot(1520, 504),
                // 房间 4
                new ExploreLevel.CoinSpot(2010, 404),
                new ExploreLevel.CoinSpot(2210, 359),
                new ExploreLevel.CoinSpot(2390, 324),
                new ExploreLevel.CoinSpot(2470, 504),
                // 房间 5
                new ExploreLevel.CoinSpot(2640, 504),
                new ExploreLevel.CoinSpot(2790, 504),
                new ExploreLevel.CoinSpot(2970, 409),
                new ExploreLevel.CoinSpot(3080, 359));
        // 3 颗晶石：P2 / P8 / P15 上方（高差 30~55px，起跳可得；P15 在门 2 之后）
        List<ExploreLevel.CoinSpot> pearls = List.of(
                new ExploreLevel.CoinSpot(420, 335),
                new ExploreLevel.CoinSpot(1650, 330),
                new ExploreLevel.CoinSpot(3065, 345));
        // 压力板：贴地（底边 540），分别位于门 1 / 门 2 左侧
        List<ExploreLevel.PressurePlate> plates = List.of(
                new ExploreLevel.PressurePlate(1050, 532, 64, 8),
                new ExploreLevel.PressurePlate(2700, 532, 64, 8));
        // 限时藤门：立地高 300px（不可跳过），踩对应压力板后开启 3.0 秒
        List<ExploreLevel.TimedGate> timedGates = List.of(
                new ExploreLevel.TimedGate(1210, 240, 48, 300, 3000),
                new ExploreLevel.TimedGate(2880, 240, 48, 300, 3000));
        List<ExploreLevel.Room> rooms = List.of(
                new ExploreLevel.Room(0, 640, "霞光草坡"),
                new ExploreLevel.Room(640, 640, "棘门初试"),
                new ExploreLevel.Room(1280, 640, "刺藤峡谷"),
                new ExploreLevel.Room(1920, 640, "赤霞高台"),
                new ExploreLevel.Room(2560, 640, "暮棘祭坛"));
        return new ExploreLevel(
                3, "赤暮棘门", 3200, 3,
                60, groundTop - Player.HEIGHT,
                platforms, checkpoints, sections, coins, pearls,
                3130, groundTop - ExploreLevel.GOAL_HEIGHT, 52.0,
                List.of(), List.of(), rooms, List.of(), plates, timedGates);
    }
}
