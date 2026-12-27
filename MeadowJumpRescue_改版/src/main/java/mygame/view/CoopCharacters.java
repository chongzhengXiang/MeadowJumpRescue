package mygame.view;

import java.util.Map;

/**
 * 双人闯关专用角色造型（视图层）：炎（男，火属性）与霜（女，水属性）。
 *
 * <p>沿用 18×24 点阵骨架、32×48 碰撞盒与 {@link PlayerArt} 绘制流程，只通过
 * {@link Skin} 的色板覆盖 + 配件点阵（{@code overlay}）区分造型，两套都不进入
 * 换肤页列表（{@code Skins.ALL}），也不写皮肤存档。</p>
 *
 * <ul>
 *   <li><b>炎</b>：赤橙火焰短发 + 金色额带 + 金色腰带，暖红上衣、深色短裤。</li>
 *   <li><b>霜</b>：冰蓝双马尾 + 粉白蝴蝶结发带 + 冰蓝伞裙，深蓝上衣、冰蓝短裙。</li>
 * </ul>
 */
public final class CoopCharacters {

    /** 炎（男，火属性）：暖色火焰造型。 */
    public static final Skin YAN = new Skin(
            "coop-yan", "炎", "双人闯关 · 男 · 火属性",
            Map.ofEntries(
                    Map.entry('H', 0xD8431E), Map.entry('h', 0xFF8A3C),
                    Map.entry('R', 0xE24A1F), Map.entry('r', 0xA82C12),
                    Map.entry('Y', 0x2F2B3D), Map.entry('y', 0x201D2E),
                    Map.entry('O', 0x7A3A1E), Map.entry('o', 0xB9662E),
                    Map.entry('w', 0xFFF1DC),
                    Map.entry('A', 0xFFC53D), Map.entry('B', 0xFFE08A)),
            Map.of(
                    0, ".....A.AA.A.......",
                    1, "....A.AAAA.A......",
                    4, "..AAAAAAAAAAAAAA..",
                    17, "...BBBBBBBBBBBB..."));

    /** 霜（女，水属性）：冷色双马尾 + 裙装造型。 */
    public static final Skin SHUANG = new Skin(
            "coop-shuang", "霜", "双人闯关 · 女 · 水属性",
            Map.ofEntries(
                    Map.entry('H', 0x2F93D6), Map.entry('h', 0x9FE4FF),
                    Map.entry('S', 0xFAD9CC), Map.entry('d', 0xEDB6A6), Map.entry('B', 0xF5A9B8),
                    Map.entry('R', 0x2B6ED6), Map.entry('r', 0x1C4C9E),
                    Map.entry('Y', 0xBFF0FF), Map.entry('y', 0x7FD0F0),
                    Map.entry('O', 0x3B7FC4), Map.entry('o', 0x8FC8F4),
                    Map.entry('w', 0xF4FAFF), Map.entry('W', 0xFFFFFF),
                    Map.entry('A', 0xFF9AD0)),
            Map.of(
                    0, ".....AAAAAAAA.....",
                    1, "HH..AA......AA..HH",
                    2, "HH..............HH",
                    3, "HH..............HH",
                    4, "HH..............HH",
                    5, "HH..............HH",
                    18, "..YYYYYYYYYYYYYY..",
                    19, ".YYYYYYYYYYYYYYYY."));

    private CoopCharacters() {
        throw new AssertionError("CoopCharacters is a constants holder");
    }

    /** 按玩家下标取造型（0 = 炎，1 = 霜）。 */
    public static Skin of(int playerIndex) {
        return playerIndex == 0 ? YAN : SHUANG;
    }
}
