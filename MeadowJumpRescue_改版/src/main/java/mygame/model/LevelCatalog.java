package mygame.model;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * 5 关静态表 + 三套平台布局（表 2、表 6-1、表 9）。
 *
 * <p>布局编号：1 = A（三块低台）；2 = B（双层高台）；3 = C（窄平台）；
 * 4 = A + 中央高台（第 3 关）；5 = B+C 全平台（第 5 关）。
 * 平台高度差都控制在 90px 以内（单次跳跃峰值约 105px，见 GameConfig 物理常量）。</p>
 */
public final class LevelCatalog {

    /** 关卡总数。 */
    public static final int STAGE_COUNT = 5;
    /** 满星总星数。 */
    public static final int MAX_STARS = STAGE_COUNT * 3;

    /** 布局 A：三块低台。 */
    public static final List<GameConfig.Platform> LAYOUT_A = List.of(
            new GameConfig.Platform(90, 450, 170, 16),
            new GameConfig.Platform(330, 390, 170, 16),
            new GameConfig.Platform(560, 450, 170, 16));

    /** 布局 B：双层高台（下层 3 块 + 上层 2 块，每层高差 90px）。 */
    public static final List<GameConfig.Platform> LAYOUT_B = List.of(
            new GameConfig.Platform(100, 450, 160, 16),
            new GameConfig.Platform(330, 450, 160, 16),
            new GameConfig.Platform(570, 450, 170, 16),
            new GameConfig.Platform(200, 360, 140, 16),
            new GameConfig.Platform(480, 360, 140, 16));

    /** 布局 C：窄平台（单块宽 90–100px）。 */
    public static final List<GameConfig.Platform> LAYOUT_C = List.of(
            new GameConfig.Platform(60, 440, 90, 16),
            new GameConfig.Platform(230, 370, 90, 16),
            new GameConfig.Platform(400, 310, 90, 16),
            new GameConfig.Platform(570, 360, 90, 16),
            new GameConfig.Platform(690, 440, 90, 16),
            new GameConfig.Platform(300, 250, 100, 16));

    /** 布局 A + 中央高台（第 3 关）。 */
    public static final List<GameConfig.Platform> LAYOUT_A_PLUS = List.of(
            new GameConfig.Platform(90, 450, 170, 16),
            new GameConfig.Platform(330, 390, 170, 16),
            new GameConfig.Platform(560, 450, 170, 16),
            new GameConfig.Platform(340, 300, 120, 16));

    /** 布局 B+C 全平台（第 5 关，8 块混排平台）。 */
    public static final List<GameConfig.Platform> LAYOUT_FULL = List.of(
            new GameConfig.Platform(80, 450, 150, 16),
            new GameConfig.Platform(300, 450, 150, 16),
            new GameConfig.Platform(540, 450, 170, 16),
            new GameConfig.Platform(170, 360, 130, 16),
            new GameConfig.Platform(410, 360, 130, 16),
            new GameConfig.Platform(640, 360, 110, 16),
            new GameConfig.Platform(250, 270, 100, 16),
            new GameConfig.Platform(460, 270, 100, 16));

    /** 5 关表（表 6-1 为建议基线）。 */
    private static final List<StageSpec> STAGES = List.of(
            new StageSpec(1, "草坪启程", 1, StageGoal.COLLECT_COINS, 6, 45, 3, 8, 10,
                    Map.of(EnemyKind.TURTLE, 2), 2, 8000, 1.00, 0),
            new StageSpec(2, "夜空蝠影", 2, StageGoal.COLLECT_COINS, 8, 45, 3, 10, 12,
                    Map.of(EnemyKind.BAT, 3, EnemyKind.TURTLE, 1), 3, 6000, 1.00, 0),
            new StageSpec(3, "黏黏草地", 4, StageGoal.STOMP_ENEMIES, 4, 50, 3, 6, 8,
                    Map.of(EnemyKind.SLIME, 3, EnemyKind.TURTLE, 2), 4, 5000, 1.00, 0),
            new StageSpec(4, "荆棘通道", 3, StageGoal.COLLECT_COINS, 10, 50, 3, 12, 14,
                    Map.of(EnemyKind.HEDGEHOG, 2), 2, 8000, 1.00, 1),
            new StageSpec(5, "终章冲刺", 5, StageGoal.COLLECT_COINS, 12, 60, 3, 14, 16,
                    Map.of(EnemyKind.BAT, 2, EnemyKind.TURTLE, 2, EnemyKind.SLIME, 2, EnemyKind.HEDGEHOG, 2),
                    6, 4000, 1.20, 1));

    /**
     * 每关固定金币点位（左上角坐标，金币 36×36）。
     * 数量严格等于表 6-1 的“金币总投放”，且均落在“站在地面/平台上就能碰到”的位置。
     */
    private static final int[][][] COIN_POSITIONS = {
            // 第 1 关（布局 A，10 枚）
            {
                    {140, 497}, {280, 497}, {420, 497}, {610, 497},
                    {130, 408}, {200, 408},
                    {370, 348}, {440, 348},
                    {610, 408}, {690, 408}
            },
            // 第 2 关（布局 B，12 枚）
            {
                    {110, 497}, {300, 497}, {450, 497}, {640, 497},
                    {130, 408}, {200, 408},
                    {360, 408}, {430, 408},
                    {610, 408}, {690, 408},
                    {250, 318}, {530, 318}
            },
            // 第 3 关（布局 A + 中央高台，8 枚）
            {
                    {150, 497}, {400, 497}, {660, 497},
                    {140, 408},
                    {390, 348}, {450, 348},
                    {370, 258}, {410, 258}
            },
            // 第 4 关（布局 C，14 枚）
            {
                    {100, 497}, {320, 497}, {520, 497}, {700, 497},
                    {70, 398},
                    {240, 328}, {275, 328},
                    {410, 268}, {445, 268},
                    {580, 318}, {615, 318},
                    {700, 398},
                    {330, 208}, {360, 208}
            },
            // 第 5 关（布局 B+C 全平台，16 枚）
            {
                    {100, 497}, {320, 497}, {420, 497}, {580, 497}, {700, 497},
                    {100, 408}, {160, 408},
                    {330, 408}, {390, 408},
                    {580, 408}, {650, 408},
                    {210, 318}, {450, 318}, {670, 318},
                    {280, 228}, {490, 228}
            }
    };

    private LevelCatalog() {
        throw new AssertionError("LevelCatalog is a constants holder");
    }

    /** 5 关表（不可变）。 */
    public static List<StageSpec> stages() {
        return STAGES;
    }

    /**
     * 取第 number 关（1 起始）。
     *
     * @throws IllegalArgumentException 关号不在 1..5
     */
    public static StageSpec stage(int number) {
        if (number < 1 || number > STAGE_COUNT) {
            throw new IllegalArgumentException("stage number out of range: " + number);
        }
        return STAGES.get(number - 1);
    }

    /** 按布局 id 返回平台列表（1=A，2=B，3=C，4=A+中央高台，5=B+C 全平台）。 */
    public static List<GameConfig.Platform> platformsFor(int layoutId) {
        return switch (layoutId) {
            case 1 -> LAYOUT_A;
            case 2 -> LAYOUT_B;
            case 3 -> LAYOUT_C;
            case 4 -> LAYOUT_A_PLUS;
            case 5 -> LAYOUT_FULL;
            default -> throw new IllegalArgumentException("unknown layout id: " + layoutId);
        };
    }

    /** 指定关卡的固定金币点位（每个元素为 {x, y}）。 */
    public static List<int[]> coinPositionsFor(int stageNumber) {
        if (stageNumber < 1 || stageNumber > STAGE_COUNT) {
            throw new IllegalArgumentException("stage number out of range: " + stageNumber);
        }
        int[][] raw = COIN_POSITIONS[stageNumber - 1];
        List<int[]> out = new ArrayList<>(raw.length);
        for (int[] p : raw) {
            out.add(new int[]{p[0], p[1]});
        }
        return out;
    }

    /** 为指定关卡创建全部固定金币（开局即可见、不消失）。 */
    public static List<Coin> coinsFor(int stageNumber) {
        List<Coin> out = new ArrayList<>();
        for (int[] p : coinPositionsFor(stageNumber)) {
            out.add(new Coin(p[0], p[1]));
        }
        return out;
    }
}
