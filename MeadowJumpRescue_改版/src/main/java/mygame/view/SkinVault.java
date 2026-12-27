package mygame.view;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

/**
 * 皮肤拥有记录（视图层存档 {@code skin-owned.txt}）：记录哪些皮肤已经解锁 / 购买。
 *
 * <pre>
 * DEEPREEF 1
 * star-mage
 * snow-traveler
 * </pre>
 *
 * <p>规则：默认皮肤始终拥有；<b>旧档兼容</b>——构造时把当前已装备的皮肤也视为已拥有
 * （在金币商店出现之前选过的皮肤不会因为升级而丢失）。购买或解锁后通过 {@link #grant(Skin)}
 * 落盘；写失败只在内存生效并返回 false，由调用方决定如何提示。</p>
 */
public final class SkinVault {

    /** 存档文件名与魔数。 */
    public static final String FILE = "skin-owned.txt";
    private static final String MAGIC = "DEEPREEF 1";

    private final Path file;
    private final Set<String> owned = new LinkedHashSet<>();

    /**
     * @param file     存档路径
     * @param equipped 当前已装备的皮肤（旧档迁移：视为已拥有）；可为 null
     */
    public SkinVault(Path file, Skin equipped) {
        if (file == null) {
            throw new IllegalArgumentException("skin vault file must not be null");
        }
        this.file = file;
        owned.add(Skins.DEFAULT.id());
        if (equipped != null) {
            owned.add(equipped.id());
        }
        load();
        // 读完文件后再补一次：防止旧档里已装备的皮肤没记在拥有列表而被锁住
        if (equipped != null) {
            owned.add(equipped.id());
        }
    }

    /** 是否已拥有该皮肤。 */
    public boolean isOwned(Skin skin) {
        return skin != null && owned.contains(skin.id());
    }

    /**
     * 解锁皮肤并落盘。
     *
     * @return true 表示已拥有且写入成功（或本来就已拥有且无需改动）；false 表示写入失败
     */
    public boolean grant(Skin skin) {
        if (skin == null || Skins.byId(skin.id()) == null) {
            return false;
        }
        if (!owned.add(skin.id())) {
            return true;
        }
        return save();
    }

    /** 已拥有的皮肤数量（测试 / 统计用）。 */
    public int ownedCount() {
        return owned.size();
    }

    /** 存档路径。 */
    public Path file() {
        return file;
    }

    private void load() {
        try {
            if (!Files.exists(file)) {
                return;
            }
            List<String> lines = Files.readString(file, StandardCharsets.UTF_8).lines()
                    .map(String::trim).filter(line -> !line.isEmpty()).toList();
            if (lines.size() < 1 || !MAGIC.equals(lines.get(0))) {
                return;
            }
            for (int i = 1; i < lines.size(); i++) {
                Skin s = Skins.byId(lines.get(i));
                if (s != null) {
                    owned.add(s.id());
                }
            }
        } catch (IOException | RuntimeException e) {
            // 坏档 / 读失败：只保留默认皮肤与已装备皮肤
        }
    }

    private boolean save() {
        Path tmp = file.resolveSibling(file.getFileName() + ".tmp");
        StringBuilder sb = new StringBuilder(MAGIC).append('\n');
        for (String id : owned) {
            sb.append(id).append('\n');
        }
        try {
            Path parent = file.toAbsolutePath().getParent();
            if (parent != null) {
                Files.createDirectories(parent);
            }
            Files.writeString(tmp, sb.toString(), StandardCharsets.UTF_8);
            try {
                Files.move(tmp, file, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);
            } catch (AtomicMoveNotSupportedException e) {
                Files.move(tmp, file, StandardCopyOption.REPLACE_EXISTING);
            }
            return true;
        } catch (IOException | RuntimeException e) {
            try {
                Files.deleteIfExists(tmp);
            } catch (IOException ignored) {
                // 忽略清理失败
            }
            return false;
        }
    }
}
