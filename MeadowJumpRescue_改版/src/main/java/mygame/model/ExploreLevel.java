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
 *
 * <p>轻量探索元素（A 阶段）：{@link #pearls()} 是藏在支线高台上的晶石；{@link #keys()} 与
 * {@link #gates()} 一一对应（下标相同），拿到钥匙即打开对应的藤蔓闸门，未持钥匙时闸门横向阻挡玩家。</p>
 *
 * <p>C2 新机制：{@link #walls()} 是可破坏藤蔓墙——未破坏时同样横向阻挡玩家，任何武器命中
 * {@link BreakWall#hp()} 次后破开（不写存档、本局内保持破坏）。</p>
 *
 * <p>C3 新机制：{@link #plates()} 与 {@link #timedGates()} 是压力板与限时藤门（下标一一对应）——
 * 未开启的棘门横向阻挡玩家；踩上对应压力板后棘门限时开启 {@link TimedGate#openMs()} 毫秒再自动关闭
 * （瞬时状态、不写存档，重开复位）。</p>
 */
public final class ExploreLevel {

    /** 终点旗包围盒尺寸（40×64，底边贴地时 y = 540 - 64 = 476）。 */
    public static final int GOAL_WIDTH = 40;
    public static final int GOAL_HEIGHT = 64;
    /** 晶石拾取盒边长。 */
    public static final int PEARL_SIZE = 20;
    /** 钥匙拾取盒尺寸（宽×高）。 */
    public static final int KEY_WIDTH = 20;
    public static final int KEY_HEIGHT = 28;
    /** 旧构造（未显式给房间划分）默认的单块房间名。 */
    private static final String DEFAULT_ROOM_NAME = "全程";

    /** 钥匙落点（左上角坐标，拾取盒尺寸见 {@link #KEY_WIDTH} / {@link #KEY_HEIGHT}）。 */
    public record KeySpot(int x, int y) {
    }

    /** 藤蔓闸门阻挡矩形：未持对应钥匙时玩家不能横向穿过。 */
    public record KeyGate(int x, int y, int width, int height) {
        public KeyGate {
            if (width <= 0 || height <= 0) {
                throw new IllegalArgumentException("gate size must be positive: " + width + "x" + height);
            }
        }
    }

    /** 可破坏藤蔓墙（C2）：阻挡矩形 + 需要被武器命中的次数（hp，1~9）。 */
    public record BreakWall(int x, int y, int width, int height, int hp) {
        /** hp 下限。 */
        public static final int MIN_HP = 1;
        /** hp 上限。 */
        public static final int MAX_HP = 9;

        public BreakWall {
            if (width <= 0 || height <= 0) {
                throw new IllegalArgumentException("wall size must be positive: " + width + "x" + height);
            }
            if (hp < MIN_HP || hp > MAX_HP) {
                throw new IllegalArgumentException("wall hp out of range " + MIN_HP + ".." + MAX_HP + ": " + hp);
            }
        }
    }

    /** 压力板（C3）：踩上后把下标对应的限时藤门打开；宽高必须为正。 */
    public record PressurePlate(int x, int y, int width, int height) {
        public PressurePlate {
            if (width <= 0 || height <= 0) {
                throw new IllegalArgumentException("plate size must be positive: " + width + "x" + height);
            }
        }
    }

    /** 限时藤门（C3）：未开启时横向阻挡玩家；踩对应压力板后开启 {@code openMs} 毫秒再自动关闭。 */
    public record TimedGate(int x, int y, int width, int height, int openMs) {
        /** 开启时长下限（毫秒）。 */
        public static final int MIN_OPEN_MS = 1000;
        /** 开启时长上限（毫秒）。 */
        public static final int MAX_OPEN_MS = 8000;

        public TimedGate {
            if (width <= 0 || height <= 0) {
                throw new IllegalArgumentException("timed gate size must be positive: " + width + "x" + height);
            }
            if (openMs < MIN_OPEN_MS || openMs > MAX_OPEN_MS) {
                throw new IllegalArgumentException("timed gate openMs out of range "
                        + MIN_OPEN_MS + ".." + MAX_OPEN_MS + ": " + openMs);
            }
        }
    }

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

    /**
     * 房间块（路线 1 房间块式迷雾）：整高（y 0..600）的纵向区域，x / width 以
     * {@link ExploreFog#CELL} 对齐，首尾相接铺满 {@code [0, worldWidth)}。
     * 玩家走进某块即整块点亮为已探索；不做非整高不规则房间（留给路线 2）。
     */
    public record Room(int x, int width, String name) {
        public Room {
            if (name == null || name.isBlank()) {
                throw new IllegalArgumentException("room name must not be blank");
            }
            if (x < 0) {
                throw new IllegalArgumentException("room x must be >= 0: " + x);
            }
            if (width <= 0) {
                throw new IllegalArgumentException("room width must be > 0: " + width);
            }
            if (x % ExploreFog.CELL != 0) {
                throw new IllegalArgumentException("room x must align to " + ExploreFog.CELL + ": " + x);
            }
        }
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
    private final List<KeySpot> keys;
    private final List<KeyGate> gates;
    private final List<BreakWall> walls;
    private final List<PressurePlate> plates;
    private final List<TimedGate> timedGates;
    private final int goalX;
    private final int goalY;
    private final double parTimeSec;
    private final List<Room> rooms;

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
     * @param pearls       晶石落点（支线高台上的可选收集品，可空）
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
        this(id, name, worldWidth, themeIndex, spawnX, spawnY, platforms, checkpoints, sections,
                coins, pearls, goalX, goalY, parTimeSec, List.of(), List.of());
    }

    /**
     * 完整构造：额外带钥匙与藤蔓闸门（一一对应，数量必须相同）。
     *
     * @param keys  钥匙落点（下标 i 的钥匙打开下标 i 的闸门）
     * @param gates 藤蔓闸门阻挡矩形
     */
    public ExploreLevel(int id, String name, int worldWidth, int themeIndex,
                        int spawnX, int spawnY,
                        List<GameConfig.Platform> platforms,
                        List<Checkpoint> checkpoints,
                        List<Section> sections,
                        List<CoinSpot> coins,
                        List<CoinSpot> pearls,
                        int goalX, int goalY, double parTimeSec,
                        List<KeySpot> keys, List<KeyGate> gates) {
        this(id, name, worldWidth, themeIndex, spawnX, spawnY, platforms, checkpoints, sections,
                coins, pearls, goalX, goalY, parTimeSec, keys, gates,
                List.of(new Room(0, worldWidth, DEFAULT_ROOM_NAME)));
    }

    /**
     * 最全构造（C2 前）：在钥匙 / 闸门之外再指定房间块划分（路线 1 房间块式迷雾）。
     *
     * @param rooms 房间块列表（整高、x / width 对齐 {@link ExploreFog#CELL}，排序后必须从 x=0
     *              首尾相接铺满 {@code [0, worldWidth)}；传空或覆盖不全直接抛异常）
     */
    public ExploreLevel(int id, String name, int worldWidth, int themeIndex,
                        int spawnX, int spawnY,
                        List<GameConfig.Platform> platforms,
                        List<Checkpoint> checkpoints,
                        List<Section> sections,
                        List<CoinSpot> coins,
                        List<CoinSpot> pearls,
                        int goalX, int goalY, double parTimeSec,
                        List<KeySpot> keys, List<KeyGate> gates,
                        List<Room> rooms) {
        this(id, name, worldWidth, themeIndex, spawnX, spawnY, platforms, checkpoints, sections,
                coins, pearls, goalX, goalY, parTimeSec, keys, gates, rooms, List.of());
    }

    /**
     * 最全构造（C2 起）：在钥匙 / 闸门、房间块之外再指定可破坏藤蔓墙。
     *
     * @param rooms 房间块列表（整高、x / width 对齐 {@link ExploreFog#CELL}，排序后必须从 x=0
     *              首尾相接铺满 {@code [0, worldWidth)}；传空或覆盖不全直接抛异常）
     * @param walls 可破坏藤蔓墙列表（可空；每面墙 hp 1~9、矩形在世界内）
     */
    public ExploreLevel(int id, String name, int worldWidth, int themeIndex,
                        int spawnX, int spawnY,
                        List<GameConfig.Platform> platforms,
                        List<Checkpoint> checkpoints,
                        List<Section> sections,
                        List<CoinSpot> coins,
                        List<CoinSpot> pearls,
                        int goalX, int goalY, double parTimeSec,
                        List<KeySpot> keys, List<KeyGate> gates,
                        List<Room> rooms, List<BreakWall> walls) {
        this(id, name, worldWidth, themeIndex, spawnX, spawnY, platforms, checkpoints, sections,
                coins, pearls, goalX, goalY, parTimeSec, keys, gates, rooms, walls,
                List.of(), List.of());
    }

    /**
     * 最全构造（C3 起）：在藤蔓墙之外再指定压力板与限时藤门（下标一一对应：板 i 开棘门 i）。
     *
     * @param rooms      房间块列表（整高、x / width 对齐 {@link ExploreFog#CELL}，排序后必须从 x=0
     *                   首尾相接铺满 {@code [0, worldWidth)}；传空或覆盖不全直接抛异常）
     * @param walls      可破坏藤蔓墙列表（可空；每面墙 hp 1~9、矩形在世界内）
     * @param plates     压力板列表（可空；与 {@code timedGates} 数量必须相同，矩形在世界内）
     * @param timedGates 限时藤门列表（可空；与 {@code plates} 数量必须相同，矩形在世界内）
     */
    public ExploreLevel(int id, String name, int worldWidth, int themeIndex,
                        int spawnX, int spawnY,
                        List<GameConfig.Platform> platforms,
                        List<Checkpoint> checkpoints,
                        List<Section> sections,
                        List<CoinSpot> coins,
                        List<CoinSpot> pearls,
                        int goalX, int goalY, double parTimeSec,
                        List<KeySpot> keys, List<KeyGate> gates,
                        List<Room> rooms, List<BreakWall> walls,
                        List<PressurePlate> plates, List<TimedGate> timedGates) {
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
        if (checkpoints == null || sections == null || coins == null || pearls == null
                || keys == null || gates == null || rooms == null || walls == null
                || plates == null || timedGates == null) {
            throw new IllegalArgumentException("explore level lists must not be null");
        }
        if (keys.size() != gates.size()) {
            throw new IllegalArgumentException("keys and gates must be paired one-to-one: keys="
                    + keys.size() + " gates=" + gates.size());
        }
        if (plates.size() != timedGates.size()) {
            throw new IllegalArgumentException("plates and timed gates must be paired one-to-one: plates="
                    + plates.size() + " timedGates=" + timedGates.size());
        }
        if (rooms.isEmpty()) {
            throw new IllegalArgumentException("rooms must not be empty");
        }
        List<Room> sortedRooms = new ArrayList<>(rooms);
        sortedRooms.sort(Comparator.comparingInt(Room::x));
        int roomCursor = 0;
        for (Room room : sortedRooms) {
            if (room.x() + room.width() > worldWidth) {
                throw new IllegalArgumentException("room out of world bounds: " + room);
            }
            if (room.width() % ExploreFog.CELL != 0 && room.x() + room.width() != worldWidth) {
                throw new IllegalArgumentException("room width must align to " + ExploreFog.CELL
                        + " unless its right edge is worldWidth: " + room);
            }
            if (room.x() != roomCursor) {
                throw new IllegalArgumentException("rooms must start at 0 and be contiguous: expect x="
                        + roomCursor + " but got " + room.x() + " (" + room.name() + ")");
            }
            roomCursor = room.x() + room.width();
        }
        if (roomCursor != worldWidth) {
            throw new IllegalArgumentException("rooms must cover worldWidth " + worldWidth
                    + " but end at " + roomCursor);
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
        for (CoinSpot p : pearls) {
            if (p.x() < 0 || p.x() + PEARL_SIZE > worldWidth || p.y() < 0 || p.y() + PEARL_SIZE > GameConfig.WORLD_HEIGHT) {
                throw new IllegalArgumentException("pearl out of world bounds: " + p);
            }
        }
        for (KeySpot k : keys) {
            if (k.x() < 0 || k.x() + KEY_WIDTH > worldWidth || k.y() < 0 || k.y() + KEY_HEIGHT > GameConfig.WORLD_HEIGHT) {
                throw new IllegalArgumentException("key out of world bounds: " + k);
            }
        }
        for (KeyGate gt : gates) {
            if (gt.x() < 0 || gt.x() + gt.width() > worldWidth
                    || gt.y() < 0 || gt.y() + gt.height() > GameConfig.WORLD_HEIGHT) {
                throw new IllegalArgumentException("gate out of world bounds: " + gt);
            }
        }
        for (BreakWall w : walls) {
            if (w.x() < 0 || w.x() + w.width() > worldWidth
                    || w.y() < 0 || w.y() + w.height() > GameConfig.WORLD_HEIGHT) {
                throw new IllegalArgumentException("wall out of world bounds: " + w);
            }
        }
        for (PressurePlate pl : plates) {
            if (pl.x() < 0 || pl.x() + pl.width() > worldWidth
                    || pl.y() < 0 || pl.y() + pl.height() > GameConfig.WORLD_HEIGHT) {
                throw new IllegalArgumentException("pressure plate out of world bounds: " + pl);
            }
        }
        for (TimedGate tg : timedGates) {
            if (tg.x() < 0 || tg.x() + tg.width() > worldWidth
                    || tg.y() < 0 || tg.y() + tg.height() > GameConfig.WORLD_HEIGHT) {
                throw new IllegalArgumentException("timed gate out of world bounds: " + tg);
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
        this.keys = List.copyOf(keys);
        this.gates = List.copyOf(gates);
        this.walls = List.copyOf(walls);
        this.plates = List.copyOf(plates);
        this.timedGates = List.copyOf(timedGates);
        this.goalX = goalX;
        this.goalY = goalY;
        this.parTimeSec = parTimeSec;
        this.rooms = List.copyOf(sortedRooms);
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

    /** 钥匙落点（下标 i 的钥匙打开下标 i 的闸门）。 */
    public List<KeySpot> keys() {
        return keys;
    }

    /** 藤蔓闸门阻挡矩形（下标 i 由下标 i 的钥匙开启）。 */
    public List<KeyGate> gates() {
        return gates;
    }

    /** 可破坏藤蔓墙（C2；未破坏时横向阻挡玩家，武器命中 hp 次破开）。 */
    public List<BreakWall> walls() {
        return walls;
    }

    /** 压力板（C3；下标 i 的板开启下标 i 的限时藤门）。 */
    public List<PressurePlate> plates() {
        return plates;
    }

    /** 限时藤门（C3；未开启时横向阻挡玩家，踩对应压力板后限时开启）。 */
    public List<TimedGate> timedGates() {
        return timedGates;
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

    /** 房间块列表（按 x 升序、首尾相接铺满世界；未显式划分时是单块 {@code [0, worldWidth)}「全程」）。 */
    public List<Room> rooms() {
        return rooms;
    }
}
