package mygame.view;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import mygame.GamePaths;

/**
 * 皮肤注册表 + 当前选择 + 选择存档（视图层）。
 *
 * <p>首批 6 款皮肤：默认「赤焰小兔」沿用原 15 色色板与原始像素；
 * 其余 5 款在 {@link Skin} 里按字符覆盖色板、叠配件点阵，各带一种 {@link SkinEffect} 特效。
 * 所有皮肤共用同一副 18×24 骨架与 32×48 碰撞盒，皮肤只改外观。</p>
 *
 * <p>存档 {@code skin-choice.txt} 与其它存档同风格，根目录两行纯文本：</p>
 * <pre>
 * DEEPREEF 1
 * star-mage
 * </pre>
 * <p>读失败或 id 不认识时静默回退默认皮肤；写失败不打断游戏，只是下次启动回到默认。</p>
 */
public final class Skins {

    /** 存档文件名与魔数。 */
    public static final String FILE = "skin-choice.txt";
    private static final String MAGIC = "DEEPREEF 1";

    /** 默认皮肤：完全沿用原 15 色色板，无配件、无特效。 */
    public static final Skin DEFAULT = new Skin("classic", "赤焰小兔", "默认 · 原 15 色色板",
            Map.of(), Map.of());

    /** 星夜法师：紫发蓝袍 + 粉色尖顶帽，帽尖星点闪烁，带星尘拖尾。 */
    public static final Skin STAR_MAGE = new Skin("star-mage", "星夜法师", "尖顶帽 · 星尘拖尾",
            Map.ofEntries(
                    Map.entry('H', 0x241C42), Map.entry('h', 0x41336E),
                    Map.entry('R', 0x2F5BD0), Map.entry('r', 0x1F3F94),
                    Map.entry('Y', 0x3A2E66), Map.entry('y', 0x2A2150),
                    Map.entry('O', 0x2E8FA8), Map.entry('o', 0x63BBD0), Map.entry('w', 0xD8E6F2),
                    Map.entry('A', 0xD96BB5)
            ),
            Map.of(
                    0, ".......AAAA.......",
                    1, "......AAAAAA......",
                    2, ".....AA*WAAAA.....",
                    3, "..AAAAAAAAAAAAAA.."
            ),
            SkinEffect.STARDUST, 0xFFF3C4, 0xD98CCB, null, 200);

    /** 雪原旅人：雪白毛色 + 青色上衣 + 珊瑚色毛线帽与围巾，带飘雪。 */
    public static final Skin SNOW_TRAVELER = new Skin("snow-traveler", "雪原旅人", "毛线帽围巾 · 飘雪",
            Map.ofEntries(
                    Map.entry('H', 0x8FA9C6), Map.entry('h', 0xF2F8FF),
                    Map.entry('R', 0x2C8C8A), Map.entry('r', 0x1E6A68),
                    Map.entry('Y', 0x4A5E78), Map.entry('y', 0x36485E),
                    Map.entry('O', 0x3E6E9E), Map.entry('o', 0x6AA0D8),
                    Map.entry('A', 0xE8604D)
            ),
            Map.of(
                    0, ".......WWWW.......",
                    1, ".....AAAAAAAA.....",
                    2, "....AAWWAAWWAA....",
                    3, "..AAAAAAAAAAAAAA..",
                    12, "...AAAAAAAAAAAA...",
                    13, "......AAAA........"
            ),
            SkinEffect.SNOWFALL, 0xFBF7F2, 0xBFD9F2,
            Map.of(
                    0, ".......WWWW.......",
                    1, ".....AAAAAAAA.....",
                    2, "....AAWWAAWWAA....",
                    3, "..AAAAAAAAAAAAAA..",
                    12, "...AAAAAAAAAAAA...",
                    13, "........AAAA......"
            ), 300);

    /** 金玉招财：红金财神帽（帽额有闪光金饰）+ 红袍金裤，带金币光点。 */
    public static final Skin FORTUNE = new Skin("fortune", "金玉招财", "财神帽 · 金币光点",
            Map.ofEntries(
                    Map.entry('H', 0x3A2A1E), Map.entry('h', 0x5C422C),
                    Map.entry('R', 0xD23A32), Map.entry('r', 0x9A2420),
                    Map.entry('Y', 0xE8B33C), Map.entry('y', 0xC28E2C),
                    Map.entry('O', 0x8A3A22), Map.entry('o', 0xC26A3E), Map.entry('w', 0xFFF3D6),
                    Map.entry('P', 0xC7303F), Map.entry('A', 0xE5A93B), Map.entry('G', 0xFFF1A8)
            ),
            Map.of(
                    0, ".....PPPPPPPP.....",
                    1, "....PPPP**PPPP....",
                    2, "..AGPPPPGGPPPPGA..",
                    3, "..AAAAAAAAAAAAAA.."
            ),
            SkinEffect.GOLD_SPARK, 0xFFF7D0, 0xF2B84A, null, 600);

    /** 机械小兔：银蓝机体 + 青色护目镜（反光随帧闪动）+ 头顶天线，带喷口电弧。 */
    public static final Skin MECH = new Skin("mech", "机械小兔", "护目镜 · 喷口电弧",
            Map.ofEntries(
                    Map.entry('H', 0x3E4E64), Map.entry('h', 0x7C90A8),
                    Map.entry('R', 0x3C6E9E), Map.entry('r', 0x274C72),
                    Map.entry('Y', 0x8FA3B8), Map.entry('y', 0x64788C),
                    Map.entry('O', 0x36465A), Map.entry('o', 0x7E94AC), Map.entry('w', 0xDCE6F0),
                    Map.entry('A', 0x4FB8D4), Map.entry('G', 0xB8F4FF), Map.entry('P', 0xFF6A5A)
            ),
            Map.of(
                    0, ".......PPPP.......",
                    1, "........AA........",
                    2, "..AAAAAAAAAAAAAA..",
                    3, "..AAA*GAAAA*GAAA.."
            ),
            SkinEffect.THRUSTER, 0xE8FFFF, 0x4FA8D0, null, 800);

    /** 暗夜忍者：深靛夜行衣蒙面 + 绯红头带（额前金属扣闪光），带残影身法。 */
    public static final Skin NINJA = new Skin("ninja", "暗夜忍者", "红头带 · 残影身法",
            Map.ofEntries(
                    Map.entry('H', 0x151A2E), Map.entry('h', 0x2A3152),
                    Map.entry('S', 0x2C3352), Map.entry('d', 0x212744), Map.entry('B', 0x262D4C),
                    Map.entry('R', 0x232B48), Map.entry('r', 0x161C31),
                    Map.entry('Y', 0x1A2038), Map.entry('y', 0x111626),
                    Map.entry('O', 0x0E1222), Map.entry('o', 0x2C3554), Map.entry('w', 0x39456A),
                    Map.entry('P', 0xC22B3E)
            ),
            Map.of(
                    0, "....PPPPPPPPPP....",
                    1, "....PPPP**PPPP....",
                    2, "..PPPPPPPPPPPPPP..",
                    3, "PPPPPPPPPPPPPPPP.."
            ),
            SkinEffect.AFTERIMAGE, 0xFFE9A8, 0x9A2438, null, 450);

    /** 可选皮肤（顺序即换肤页展示顺序）。 */
    public static final List<Skin> ALL = List.of(DEFAULT, STAR_MAGE, SNOW_TRAVELER, FORTUNE, MECH, NINJA);

    private static Skin current = DEFAULT;
    private static boolean loaded = false;

    private Skins() {
        throw new AssertionError("Skins is a utility class");
    }

    /** 当前装备的皮肤（首次访问时从 skin-choice.txt 读入）。 */
    public static Skin current() {
        ensureLoaded();
        return current;
    }

    /** 当前皮肤在 {@link #ALL} 中的下标。 */
    public static int currentIndex() {
        ensureLoaded();
        int i = ALL.indexOf(current);
        return i < 0 ? 0 : i;
    }

    /** 装备指定皮肤：立即生效并落盘（失败静默忽略）。 */
    public static void selectIndex(int index) {
        int i = Math.max(0, Math.min(ALL.size() - 1, index));
        current = ALL.get(i);
        loaded = true;
        save();
    }

    /** 按 id 查皮肤，不认识返回 null。 */
    public static Skin byId(String id) {
        if (id == null) {
            return null;
        }
        for (Skin s : ALL) {
            if (s.id().equals(id)) {
                return s;
            }
        }
        return null;
    }

    private static void ensureLoaded() {
        if (loaded) {
            return;
        }
        loaded = true;
        current = ALL.get(0);
        try {
            Path file = GamePaths.of(FILE);
            if (!Files.exists(file)) {
                return;
            }
            List<String> lines = Files.readString(file, StandardCharsets.UTF_8).lines()
                    .map(String::trim).filter(line -> !line.isEmpty()).toList();
            if (lines.size() < 2 || !MAGIC.equals(lines.get(0))) {
                return;
            }
            Skin match = byId(lines.get(1));
            if (match != null) {
                current = match;
            }
        } catch (IOException | RuntimeException e) {
            // 坏档 / 读失败：静默回退默认皮肤
        }
    }

    private static void save() {
        try {
            Files.writeString(GamePaths.of(FILE),
                    MAGIC + System.lineSeparator() + current.id() + System.lineSeparator(),
                    StandardCharsets.UTF_8);
        } catch (IOException | RuntimeException e) {
            // 写失败不打断游戏
        }
    }
}
