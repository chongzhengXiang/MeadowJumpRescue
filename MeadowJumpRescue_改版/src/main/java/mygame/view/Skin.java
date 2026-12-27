package mygame.view;

import java.util.Map;

/**
 * 角色皮肤定义（视图层）：同一副 18×24 点阵骨架，换色板 + 叠配件 + 配一组视图特效。
 *
 * <p>皮肤不参与任何玩法逻辑：碰撞盒、姿态、物理全部保持原样，只在
 * {@link PlayerArt} 画像素时决定"某个字符用哪个颜色、哪些格子被配件盖住"，
 * 以及由 {@link SkinFx} 在玩家身周画完全无状态的粒子特效。</p>
 *
 * <ul>
 *   <li>{@code colors}：字符 → 颜色覆盖。只写要改的字符（H/h 毛色、R/r 上衣、A 配件等），
 *       未覆盖的字符回退到 {@link PlayerArt#colorOf(char)} 的原始 15 色色板；</li>
 *   <li>{@code overlay} / {@code overlayAlt}：行号 → 18 字符的配件层。非 '.' 位置覆盖底图对应像素，
 *       '.' 表示保留底图；{@code overlayAlt} 是"动起来的那一帧"（如围巾飘起），
 *       为空时只用 {@code overlay}；</li>
 *   <li>{@link #GLINT}（{@code '*'}）：闪光像素，颜色在 {@code glintBright} 与 {@code glintDim} 之间随帧交替；</li>
 *   <li>{@code effect}：皮肤特效种类，见 {@link SkinEffect}。</li>
 * </ul>
 */
public final class Skin {

    /** 配件层专用字符。 */
    public static final char ACC = 'A';
    /** 闪光字符：亮 / 暗随帧交替，用来做帽饰、护目镜的高光闪烁。 */
    public static final char GLINT = '*';

    private final String id;
    private final String name;
    private final String tag;
    private final Map<Character, Integer> colors;
    private final Map<Integer, String> overlay;
    private final Map<Integer, String> overlayAlt;
    private final SkinEffect effect;
    private final int glintBright;
    private final int glintDim;
    /** 金币价格：0 表示默认免费拥有，正数表示需要在换肤页用金币购买。 */
    private final int price;

    /**
     * 基础构造：无闪光、无交替帧、无特效。
     *
     * @param id      存档用的稳定标识（英文短横线命名）
     * @param name    界面显示名
     * @param tag     一句话说明（配色 / 配件）
     * @param colors  字符 → RGB 覆盖表，未列出的字符走原始色板
     * @param overlay 行号 → 18 字符配件点阵，可为空 Map
     */
    public Skin(String id, String name, String tag,
                Map<Character, Integer> colors, Map<Integer, String> overlay) {
        this(id, name, tag, colors, overlay, SkinEffect.NONE, 0, 0, null, 0);
    }

    /**
     * 完整构造（无价格，等价于 price = 0）。
     */
    public Skin(String id, String name, String tag,
                Map<Character, Integer> colors, Map<Integer, String> overlay,
                SkinEffect effect, int glintBright, int glintDim,
                Map<Integer, String> overlayAlt) {
        this(id, name, tag, colors, overlay, effect, glintBright, glintDim, overlayAlt, 0);
    }

    /**
     * 完整构造（带金币价格）。
     *
     * @param overlayAlt 交替配件层（跑动 / 律动帧），为空时等同于 {@code overlay}
     * @param effect     皮肤特效（{@link SkinEffect}）
     * @param glintBright 闪光像素亮帧颜色
     * @param glintDim    闪光像素暗帧颜色
     * @param price       金币价格（0 表示默认免费拥有；负数按 0 处理）
     */
    public Skin(String id, String name, String tag,
                Map<Character, Integer> colors, Map<Integer, String> overlay,
                SkinEffect effect, int glintBright, int glintDim,
                Map<Integer, String> overlayAlt, int price) {
        if (id == null || id.isBlank()) {
            throw new IllegalArgumentException("skin id must not be blank");
        }
        if (name == null || name.isBlank()) {
            throw new IllegalArgumentException("skin name must not be blank");
        }
        this.id = id;
        this.name = name;
        this.tag = tag == null ? "" : tag;
        this.colors = Map.copyOf(colors == null ? Map.of() : colors);
        this.overlay = validateOverlay(overlay, "overlay");
        this.overlayAlt = validateOverlay(overlayAlt, "overlayAlt");
        this.effect = effect == null ? SkinEffect.NONE : effect;
        this.glintBright = glintBright;
        this.glintDim = glintDim;
        this.price = Math.max(0, price);
    }

    private static Map<Integer, String> validateOverlay(Map<Integer, String> ov, String field) {
        if (ov == null || ov.isEmpty()) {
            return Map.of();
        }
        for (Map.Entry<Integer, String> e : ov.entrySet()) {
            Integer row = e.getKey();
            String art = e.getValue();
            if (row == null || row < 0 || row >= PlayerArt.LOGICAL_H) {
                throw new IllegalArgumentException(field + " row out of range: " + row);
            }
            if (art == null || art.length() != PlayerArt.LOGICAL_W) {
                throw new IllegalArgumentException(
                        field + " row " + row + " must be " + PlayerArt.LOGICAL_W + " chars");
            }
        }
        return Map.copyOf(ov);
    }

    public String id() {
        return id;
    }

    public String name() {
        return name;
    }

    public String tag() {
        return tag;
    }

    /** 金币价格（0 = 默认免费拥有；正数 = 需在换肤页购买）。 */
    public int price() {
        return price;
    }

    /** 皮肤特效种类。 */
    public SkinEffect effect() {
        return effect;
    }

    public int glintBright() {
        return glintBright;
    }

    public int glintDim() {
        return glintDim;
    }

    /** 字符最终颜色：皮肤覆盖优先，未覆盖回退原始 15 色色板。 */
    public int colorOf(char ch) {
        Integer rgb = colors.get(ch);
        if (rgb != null) {
            return rgb;
        }
        return PlayerArt.colorOf(ch);
    }

    /** 取指定行的主配件点阵；该行没有配件返回 null。 */
    public String overlayRow(int row) {
        return overlay.get(row);
    }

    /**
     * 取指定行的配件点阵。
     *
     * @param animFrame true 取交替帧（动起来的那一帧）；交替帧为空时回退主配件层
     */
    public String overlayRow(int row, boolean animFrame) {
        if (animFrame && !overlayAlt.isEmpty()) {
            String alt = overlayAlt.get(row);
            if (alt != null) {
                return alt;
            }
        }
        return overlay.get(row);
    }

    /** 是否带配件层。 */
    public boolean hasOverlay() {
        return !overlay.isEmpty();
    }

    /** 是否定义了交替配件层（动起来的那一帧，如飘起的围巾尾巴）。 */
    public boolean hasAltOverlay() {
        return !overlayAlt.isEmpty();
    }

    /** 是否带闪光像素（定义了亮暗两色且配件层里出现 {@link #GLINT}）。 */
    public boolean hasGlint() {
        return glintBright != 0 || glintDim != 0;
    }
}
