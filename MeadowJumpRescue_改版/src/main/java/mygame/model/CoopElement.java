package mygame.model;

/**
 * 双人闯关的元素属性（炎 / 霜）：决定角色能安全穿过哪一种元素池，以及晶石与门的归属。
 *
 * <p>两位角色共用同一套物理与操作手感，差别只在元素与配色（参考「森林冰火人」：
 * 火娃能走熔岩、水娃能走水池，反过来则受伤）。</p>
 */
public enum CoopElement {

    /** 炎（男，火属性）：可安全穿过熔岩池，碰到水池会受伤。 */
    FIRE("炎", "火", "火属性：可安全穿过熔岩池，碰到水池会受伤"),
    /** 霜（女，水属性）：可安全穿过水池，碰到熔岩池会受伤。 */
    WATER("霜", "水", "水属性：可安全穿过水池，碰到熔岩池会受伤");

    private final String charName;
    private final String elementName;
    private final String description;

    CoopElement(String charName, String elementName, String description) {
        this.charName = charName;
        this.elementName = elementName;
        this.description = description;
    }

    /** 角色名：炎 / 霜。 */
    public String charName() {
        return charName;
    }

    /** 元素名：火 / 水。 */
    public String elementName() {
        return elementName;
    }

    /** 一句话规则说明。 */
    public String description() {
        return description;
    }

    /** 完整称呼，例如「炎（火）」。 */
    public String label() {
        return charName + "（" + elementName + "）";
    }

    /** 玩家下标（0 = 炎，1 = 霜）。 */
    public int playerIndex() {
        return ordinal();
    }

    /**
     * 碰到 {@code hazardElement} 属性的元素池是否会受伤：同属性安全，异属性受伤。
     */
    public boolean hurtBy(CoopElement hazardElement) {
        return hazardElement != null && hazardElement != this;
    }

    /** 按玩家下标取元素（越界抛异常）。 */
    public static CoopElement ofPlayer(int index) {
        CoopElement[] v = values();
        if (index < 0 || index >= v.length) {
            throw new IllegalArgumentException("coop player index out of range: " + index);
        }
        return v[index];
    }
}
