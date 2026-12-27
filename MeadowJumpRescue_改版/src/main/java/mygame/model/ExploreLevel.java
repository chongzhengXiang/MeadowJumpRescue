package mygame.model;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

/**
 * 探索闯关关卡数据（不可变）：比单屏关卡多一个 {@link #worldWidth}（可大于 800，地图向右延伸）。
 *
 * <p>数据全部使用全图坐标（左上角为原点，x 向右、y 向下，高度恒为 {@link GameConfig#WORLD_HEIGHT}）。
 * 关卡由「区段（Section）」拼成：玩家中心 x 第一次越过区段的 {@code startX} 时，该区段里的敌人
 * 按给定落点一次性生成（带 0.6s 预警）。检查点按 x 升序排列，玩家碰到即激活为最近重生点。</p>
 */
public final class ExploreLevel {

    /** 终点旗包围盒尺寸（40×64，底边贴地时 y = 540 - 64 = 476）。 */
    public static final int GOAL_WIDTH = 40;
    public static final int GOAL_HEIGHT = 64;

    /** 一个敌人的固定出生落点：种类、左上角坐标 (x, y)、初始朝向（-1 左 / 1 右）。 */
    public record EnemySpawn(EnemyKind kind, int x, int y, int direction) {
        public EnemySpawn {
            if (kind == null) {
                throw new IllegalArgumentException("enemy kind must not be null");
            }
            if (direction == 0) {
                throw new IllegalArgumentException("enemy direction must be -1 or 1");
            }
        }
    }

    /** 刷怪区段：玩家中心 x 第一次达到 {@code startX} 时生成该区段全部敌人。 */
    public record Section(int startX, List<EnemySpawn> spawns) {
        public Section {
            if (spawns == null) {
                throw new IllegalArgumentException("section spawns must not be null");
            }
            spawns = List.copyOf(spawns);
        }
    }

    /** 金币落点（左上角坐标；金币尺寸见 {@link Coin#SIZE}）。 */
    public record CoinSpot(int x, int y) {
    }

    private final int id;
    private final String name;
    private final int worldWidth;
    private final int themeIndex;
    private final int spawnX;
    private final int spawnY;
    private final List<GameConfig.Platform> platforms;
    private final List<Checkpoint> checkpoints;
    private final List<Section> sections;
    private final List<CoinSpot> coins;
    private final List<CoinSpot> pearls;
    private final int goalX;
    private final int goalY;
    private final double parTimeSec;

    /**
     * @param id           关卡编号（≥ 1）
     * @param name         关卡名
     * @param worldWidth   世界宽度（≥ 800，地图只向右延伸，高度固定 600）
     * @param themeIndex   场景主题下标（对应 {@code Scenes.all()} 的下标，越界时由视图层回落到 0）
     * @param spawnX       玩家出生点 x
     * @param spawnY       玩家出生点 y
     * @param platforms    全图平台列表（单向平台，不能放超出世界范围）
     * @param checkpoints  检查点列表（按 x 升序；构造时会自动排序）
     * @param sections     刷怪区段列表
     * @param coins        金币落点
     * @param pearls       晶石落点（首版仅占位，可空）
     * @param goalX        终点旗左上角 x
     * @param goalY        终点旗左上角 y
     * @param parTimeSec   参考用时（秒，用于后续评价）
     */
    public ExploreLevel(int id, String name, int worldWidth, int themeIndex,
                        int spawnX, int spawnY,
                        List<GameConfig.Platform> platforms,
                        List<Checkpoint> checkpoints,
                        List<Section> sections,
                        List<CoinSpot> coins,
                        List<CoinSpot> pearls,
                        int goalX, int goalY, double parTimeSec) {
        if (id < 1) {
            throw new IllegalArgumentException("explore level id must be >= 1: " + id);
        }
        if (name == null || name.isBlank()) {
            throw new IllegalArgumentException("explore level name must not be blank");
        }
        if (worldWidth < GameConfig.WORLD_WIDTH) {
            throw new IllegalArgumentException("worldWidth must be >= " + GameConfig.WORLD_WIDTH + ": " + worldWidth);
        }
        if (platforms == null) {
            throw new IllegalArgumentException("platforms must not be null");
        }
        if (checkpoints == null || sections == null || coins == null || pearls == null) {
            throw new IllegalArgumentException("explore level lists must not be null");
        }
        if (goalX < 0 || goalX + GOAL_WIDTH > worldWidth || goalY < 0 || goalY + GOAL_HEIGHT > GameConfig.WORLD_HEIGHT) {
            throw new IllegalArgumentException("goal out of world bounds: " + goalX + "," + goalY);
        }
        if (!Double.isFinite(parTimeSec) || parTimeSec <= 0) {
            throw new IllegalArgumentException("parTimeSec must be positive: " + parTimeSec);
        }
        if (spawnX < 0 || spawnX + Player.WIDTH > worldWidth || spawnY < 0 || spawnY + Player.HEIGHT > GameConfig.WORLD_HEIGHT) {
            throw new IllegalArgumentException("spawn out of world bounds: " + spawnX + "," + spawnY);
        }
        for (GameConfig.Platform p : platforms) {
            if (p.x() < 0 || p.x() + p.width() > worldWidth || p.y() < 0 || p.y() + p.height() > GameConfig.WORLD_HEIGHT) {
                throw new IllegalArgumentException("platform out of world bounds: " + p);
            }
        }
        List<Checkpoint> sortedCps = new ArrayList<>(checkpoints);
        sortedCps.sort(Comparator.comparingInt(Checkpoint::x));
        for (Checkpoint cp : sortedCps) {
            if (cp.x() < 0 || cp.x() + cp.width() > worldWidth || cp.y() < 0 || cp.y() + cp.height() > GameConfig.WORLD_HEIGHT) {
                throw new IllegalArgumentException("checkpoint out of world bounds: " + cp);
            }
        }
        for (Section sec : sections) {
            if (sec.startX() < 0 || sec.startX() > worldWidth) {
                throw new IllegalArgumentException("section startX out of world bounds: " + sec.startX());
            }
            for (EnemySpawn sp : sec.spawns()) {
                if (sp.x() < 0 || sp.x() >= worldWidth || sp.y() < 0 || sp.y() >= GameConfig.WORLD_HEIGHT) {
                    throw new IllegalArgumentException("enemy spawn out of world bounds: " + sp);
                }
            }
        }
        for (CoinSpot c : coins) {
            if (c.x() < 0 || c.x() + Coin.SIZE > worldWidth || c.y() < 0 || c.y() + Coin.SIZE > GameConfig.WORLD_HEIGHT) {
                throw new IllegalArgumentException("coin out of world bounds: " + c);
            }
        }
        this.id = id;
        this.name = name;
        this.worldWidth = worldWidth;
        this.themeIndex = themeIndex;
        this.spawnX = spawnX;
        this.spawnY = spawnY;
        this.platforms = List.copyOf(platforms);
        this.checkpoints = List.copyOf(sortedCps);
        this.sections = List.copyOf(sections);
        this.coins = List.copyOf(coins);
        this.pearls = List.copyOf(pearls);
        this.goalX = goalX;
        this.goalY = goalY;
        this.parTimeSec = parTimeSec;
    }

    public int id() {
        return id;
    }

    public String name() {
        return name;
    }

    public int worldWidth() {
        return worldWidth;
    }

    public int themeIndex() {
        return themeIndex;
    }

    public int spawnX() {
        return spawnX;
    }

    public int spawnY() {
        return spawnY;
    }

    public List<GameConfig.Platform> platforms() {
        return platforms;
    }

    public List<Checkpoint> checkpoints() {
        return checkpoints;
    }

    public List<Section> sections() {
        return sections;
    }

    public List<CoinSpot> coins() {
        return coins;
    }

    public List<CoinSpot> pearls() {
        return pearls;
    }

    public int goalX() {
        return goalX;
    }

    public int goalY() {
        return goalY;
    }

    public double parTimeSec() {
        return parTimeSec;
    }
}
