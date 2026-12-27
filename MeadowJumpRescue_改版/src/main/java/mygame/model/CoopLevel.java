package mygame.model;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * 双人闯关单关定义（只读）：场景主题、出生点、平台、元素池、压力板与吊桥、晶石、护符、双出口门。
 *
 * <p>坐标与现有游戏一致：800×600 单屏，地面顶部 y = 540，角色碰撞盒 32×48。
 * 所有几何都以左上角坐标 + 宽高描述；压力板的 {@code y} 是“可站立表面”的高度（脚底坐标），
 * 与平台顶 / 地面顶对齐。</p>
 *
 * <p>只描述静态关卡数据，不包含任何运行状态；运行状态在
 * {@code mygame.controller.CoopController} 里维护。</p>
 */
public final class CoopLevel {

    /** 晶石的碰撞与绘制尺寸（像素，正方形）。 */
    public static final int CRYSTAL_SIZE = 20;
    /** 护符的碰撞与绘制尺寸（像素，正方形）。 */
    public static final int CHARM_SIZE = 20;
    /** 出口门的绘制尺寸（像素）。 */
    public static final int DOOR_WIDTH = 40;
    public static final int DOOR_HEIGHT = 56;

    /** 两位玩家的出生点（玩家碰撞盒左上角坐标）。 */
    public record Spawn(int x, int y) {
    }

    /** 元素池：{@code element} 是池子的属性，异属性角色碰到会受伤。 */
    public record Pool(CoopElement element, int x, int y, int width, int height) {
    }

    /** 晶石：只有同属性角色能拾取。{@code x}/{@code y} 为 20×20 碰撞盒左上角。 */
    public record Crystal(CoopElement element, int x, int y) {
    }

    /** 护符：任意角色可拾取，抵消下一次伤害。 */
    public record Charm(int x, int y) {
    }

    /**
     * 压力板：{@code y} 是脚底所在的表面高度（地面 / 平台顶）；站上去就压住，
     * 控制编号为 {@code bridgeIndex} 的吊桥升起。
     */
    public record Plate(int x, int y, int width, int bridgeIndex) {
    }

    /** 吊桥：升起时作为单向平台生效。{@code x}/{@code y} 为平台左上角。 */
    public record Bridge(int x, int y, int width, int height) {
    }

    /** 出口门：{@code element} 对应的角色站入门框（水平中心落在门内）才算就位。 */
    public record Door(CoopElement element, int x, int y, int width, int height) {
    }

    private final int number;
    private final String name;
    private final String sceneId;
    private final String hint;
    private final int initialLives;
    private final double parTimeSec;
    private final List<GameConfig.Platform> platforms;
    private final List<Spawn> spawns;
    private final List<Pool> pools;
    private final List<Crystal> crystals;
    private final Charm charm;
    private final List<Plate> plates;
    private final List<Bridge> bridges;
    private final List<Door> doors;

    /**
     * @param number       关卡编号（从 1 开始）
     * @param name         关卡名（界面显示）
     * @param sceneId      场景主题 id（对应 {@code view.scene.Scenes.byId}）
     * @param hint         开局 HUD 提示（可为空字符串）
     * @param initialLives 共享爱心数（≥ 1）
     * @param parTimeSec   三星评价的用时门槛（秒，> 0）：通关用时不超过它可多得 1★
     * @param platforms    静态平台（不含吊桥）
     * @param spawns       两个出生点，顺序为 炎、霜
     * @param pools        元素池
     * @param crystals     晶石
     * @param charm        护符；可为 null 表示本关没有
     * @param plates       压力板
     * @param bridges      吊桥
     * @param doors        出口门：必须恰好一扇火门（炎）和一扇水门（霜）
     */
    public CoopLevel(int number, String name, String sceneId, String hint, int initialLives,
                     double parTimeSec,
                     List<GameConfig.Platform> platforms, List<Spawn> spawns,
                     List<Pool> pools, List<Crystal> crystals, Charm charm,
                     List<Plate> plates, List<Bridge> bridges, List<Door> doors) {
        if (number < 1) {
            throw new IllegalArgumentException("coop level number must be positive: " + number);
        }
        if (name == null || name.isBlank()) {
            throw new IllegalArgumentException("coop level name must not be blank");
        }
        if (sceneId == null || sceneId.isBlank()) {
            throw new IllegalArgumentException("coop level sceneId must not be blank");
        }
        if (initialLives < 1) {
            throw new IllegalArgumentException("coop level initialLives must be >= 1");
        }
        if (!(parTimeSec > 0) || Double.isInfinite(parTimeSec)) {
            throw new IllegalArgumentException("coop level parTimeSec must be positive and finite: " + parTimeSec);
        }
        this.number = number;
        this.name = name;
        this.sceneId = sceneId;
        this.hint = hint == null ? "" : hint;
        this.initialLives = initialLives;
        this.parTimeSec = parTimeSec;
        this.platforms = List.copyOf(requireNoNull(platforms, "platforms"));
        this.spawns = List.copyOf(requireNoNull(spawns, "spawns"));
        if (this.spawns.size() != 2) {
            throw new IllegalArgumentException("coop level needs exactly 2 spawns (fire, water)");
        }
        this.pools = List.copyOf(requireNoNull(pools, "pools"));
        this.crystals = List.copyOf(requireNoNull(crystals, "crystals"));
        this.charm = charm;
        this.plates = List.copyOf(requireNoNull(plates, "plates"));
        this.bridges = List.copyOf(requireNoNull(bridges, "bridges"));
        this.doors = List.copyOf(requireNoNull(doors, "doors"));
        validateReferences();
    }

    private static <T> List<T> requireNoNull(List<T> list, String field) {
        if (list == null) {
            throw new IllegalArgumentException("coop level " + field + " must not be null");
        }
        List<T> copy = new ArrayList<>(list.size());
        for (T t : list) {
            if (t == null) {
                throw new IllegalArgumentException("coop level " + field + " must not contain null");
            }
            copy.add(t);
        }
        return copy;
    }

    private void validateReferences() {
        Set<CoopElement> doorElements = new HashSet<>();
        for (Door d : doors) {
            doorElements.add(d.element());
        }
        if (doors.size() != 2 || !doorElements.contains(CoopElement.FIRE)
                || !doorElements.contains(CoopElement.WATER)) {
            throw new IllegalArgumentException("coop level needs exactly one fire door and one water door");
        }
        for (Plate p : plates) {
            if (p.bridgeIndex() < 0 || p.bridgeIndex() >= bridges.size()) {
                throw new IllegalArgumentException("plate references unknown bridge index: " + p.bridgeIndex());
            }
            if (p.width() <= 0) {
                throw new IllegalArgumentException("plate width must be positive");
            }
        }
        for (Bridge b : bridges) {
            if (b.width() <= 0 || b.height() <= 0) {
                throw new IllegalArgumentException("bridge size must be positive");
            }
        }
        for (Crystal c : crystals) {
            if (c.element() == null) {
                throw new IllegalArgumentException("crystal element must not be null");
            }
        }
        for (Pool p : pools) {
            if (p.element() == null) {
                throw new IllegalArgumentException("pool element must not be null");
            }
            if (p.width() <= 0 || p.height() <= 0) {
                throw new IllegalArgumentException("pool size must be positive");
            }
        }
    }

    public int number() {
        return number;
    }

    public String name() {
        return name;
    }

    public String sceneId() {
        return sceneId;
    }

    public String hint() {
        return hint;
    }

    public int initialLives() {
        return initialLives;
    }

    /** 三星评价的用时门槛（秒）：通关用时不超过它可多得 1★。 */
    public double parTimeSec() {
        return parTimeSec;
    }

    public List<GameConfig.Platform> platforms() {
        return platforms;
    }

    public List<Spawn> spawns() {
        return spawns;
    }

    /** 指定玩家的出生点（0 = 炎，1 = 霜）。 */
    public Spawn spawnOf(CoopElement element) {
        return spawns.get(element.playerIndex());
    }

    public List<Pool> pools() {
        return pools;
    }

    public List<Crystal> crystals() {
        return crystals;
    }

    public Charm charm() {
        return charm;
    }

    public List<Plate> plates() {
        return plates;
    }

    public List<Bridge> bridges() {
        return bridges;
    }

    public List<Door> doors() {
        return doors;
    }

    /** 指定元素的出口门；关卡校验保证一定存在。 */
    public Door doorOf(CoopElement element) {
        for (Door d : doors) {
            if (d.element() == element) {
                return d;
            }
        }
        throw new IllegalStateException("no door for " + element);
    }

    /** 某元素的晶石总数。 */
    public int crystalTotal(CoopElement element) {
        int n = 0;
        for (Crystal c : crystals) {
            if (c.element() == element) {
                n++;
            }
        }
        return n;
    }

    /** 本关晶石总数（红 + 蓝）。 */
    public int crystalTotal() {
        return crystals.size();
    }
}
