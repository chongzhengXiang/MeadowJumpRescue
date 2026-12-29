package mygame.model;

import java.util.BitSet;
import java.util.List;

/**
 * 探索闯关「小地图 + 迷雾」的格网模型（纯逻辑，不涉及绘制与存档 IO）。
 *
 * <p>存储粒度：{@link #CELL} 世界像素一格，横向 160px 一格（一屏 800px 正好 5 格），
 * 纵向同样 160px 一格（高 600px 共 4 行）。位图编码：位下标为 {@code row * cols + col}
 * （行优先，从左上往右下），存档时写成长度 {@code cols * rows} 的 '0'/'1' 字符串，便于人工排查坏档。</p>
 *
 * <p>点亮规则（路线 1 房间块式迷雾）：探索以房间块（{@link ExploreLevel.Room}，整高、列对齐 160）
 * 为单位——走进某房间即把该房间覆盖的列 × 全部行整块置位（{@link #markRoom} / {@link #markRoomAt}）；
 * 读档时用 {@link #snapToRooms} 把「沾到任意一格」的旧房间补满整块，保证房间块要么全亮要么全灭。
 * 已点亮内容只增不减。</p>
 */
public final class ExploreFog {

    /** 探索格边长（世界像素）。 */
    public static final int CELL = 160;

    private ExploreFog() {
        throw new AssertionError("ExploreFog is a utility class");
    }

    /** 给定世界宽度的格列数（向上取整）。 */
    public static int cols(int worldWidth) {
        if (worldWidth < GameConfig.WORLD_WIDTH) {
            throw new IllegalArgumentException("worldWidth must be >= " + GameConfig.WORLD_WIDTH + ": " + worldWidth);
        }
        return (worldWidth + CELL - 1) / CELL;
    }

    /** 格行数（世界高度固定 600，恒为 4 行）。 */
    public static int rows() {
        return (GameConfig.WORLD_HEIGHT + CELL - 1) / CELL;
    }

    /** 总格数。 */
    public static int cellCount(int worldWidth) {
        return cols(worldWidth) * rows();
    }

    /** 世界 x 所在列（越界自动夹到首 / 末列）。 */
    public static int colOf(int worldX, int worldWidth) {
        int c = Math.floorDiv(worldX, CELL);
        return Math.max(0, Math.min(cols(worldWidth) - 1, c));
    }

    /** 世界 y 所在行（越界自动夹到首 / 末行）。 */
    public static int rowOf(int worldY) {
        int r = Math.floorDiv(worldY, CELL);
        return Math.max(0, Math.min(rows() - 1, r));
    }

    /** 位下标：行优先。 */
    public static int indexOf(int col, int row, int cols) {
        return row * cols + col;
    }

    /** 某格是否已探索（越界返回 false）。 */
    public static boolean isExplored(BitSet fog, int col, int row, int cols) {
        if (fog == null || col < 0 || col >= cols || row < 0 || row >= rows()) {
            return false;
        }
        return fog.get(indexOf(col, row, cols));
    }

    /**
     * 把房间块覆盖的全部格子（房间列范围 × 全部行）并入已探索位图。
     *
     * @param fog        已探索位图（原地修改）
     * @param worldWidth 世界宽度
     * @param room       房间块（整高、x 对齐 {@link #CELL}）
     * @return 是否有新格子被点亮（房间已全亮时返回 false）
     */
    public static boolean markRoom(BitSet fog, int worldWidth, ExploreLevel.Room room) {
        if (fog == null || room == null || room.x() < 0 || room.x() >= worldWidth) {
            return false;
        }
        int cols = cols(worldWidth);
        int rows = rows();
        int c0 = room.x() / CELL;
        int c1 = Math.min(cols - 1, (room.x() + room.width() - 1) / CELL);
        boolean changed = false;
        for (int c = c0; c <= c1; c++) {
            for (int r = 0; r < rows; r++) {
                int i = indexOf(c, r, cols);
                if (!fog.get(i)) {
                    fog.set(i);
                    changed = true;
                }
            }
        }
        return changed;
    }

    /**
     * 把世界坐标 {@code worldX} 所在房间整块点亮。
     *
     * @return 本次新点亮的房间下标；房间已亮或 {@code worldX} 越界时返回 -1
     */
    public static int markRoomAt(BitSet fog, int worldWidth, List<ExploreLevel.Room> rooms, int worldX) {
        if (fog == null || rooms == null || worldX < 0 || worldX >= worldWidth) {
            return -1;
        }
        for (int i = 0; i < rooms.size(); i++) {
            ExploreLevel.Room room = rooms.get(i);
            if (room != null && worldX >= room.x() && worldX < room.x() + room.width()) {
                return markRoom(fog, worldWidth, room) ? i : -1;
            }
        }
        return -1;
    }

    /**
     * 旧档迁移 / 块完整性归一：某房间只要已有任意一格亮，就把该房间整块补满；
     * 不跨房间扩散（没沾到的房间保持原样）。
     *
     * @return 是否有新格子被补齐
     */
    public static boolean snapToRooms(BitSet fog, int worldWidth, List<ExploreLevel.Room> rooms) {
        if (fog == null || rooms == null) {
            return false;
        }
        int cols = cols(worldWidth);
        int rows = rows();
        boolean changed = false;
        for (ExploreLevel.Room room : rooms) {
            if (room == null || room.x() < 0 || room.x() >= worldWidth) {
                continue;
            }
            int c0 = room.x() / CELL;
            int c1 = Math.min(cols - 1, (room.x() + room.width() - 1) / CELL);
            boolean any = false;
            for (int c = c0; c <= c1 && !any; c++) {
                for (int r = 0; r < rows; r++) {
                    if (fog.get(indexOf(c, r, cols))) {
                        any = true;
                        break;
                    }
                }
            }
            if (any && markRoom(fog, worldWidth, room)) {
                changed = true;
            }
        }
        return changed;
    }

    /** 清掉超出当前格网范围的位（读档 / 关卡变宽变窄时对齐用）。 */
    public static void trim(BitSet fog, int worldWidth) {
        if (fog == null) {
            return;
        }
        int max = cellCount(worldWidth);
        if (fog.length() > max) {
            fog.clear(max, fog.length());
        }
    }

    /** 已探索格数（只统计当前格网范围内的位）。 */
    public static int count(BitSet fog, int worldWidth) {
        if (fog == null) {
            return 0;
        }
        return fog.get(0, cellCount(worldWidth)).cardinality();
    }

    /** 探索百分比（向下取整：全部点亮才显示 100）。 */
    public static int percent(BitSet fog, int worldWidth) {
        int total = cellCount(worldWidth);
        if (total <= 0) {
            return 0;
        }
        return count(fog, worldWidth) * 100 / total;
    }

    /** 编码为 '0'/'1' 字符串（行优先，长度 cols * rows）。 */
    public static String toBitString(BitSet fog, int worldWidth) {
        int cols = cols(worldWidth);
        int rows = rows();
        StringBuilder sb = new StringBuilder(cols * rows);
        for (int r = 0; r < rows; r++) {
            for (int c = 0; c < cols; c++) {
                sb.append(fog != null && fog.get(indexOf(c, r, cols)) ? '1' : '0');
            }
        }
        return sb.toString();
    }

    /**
     * 解析 '0'/'1' 字符串为位图。
     *
     * @throws IllegalArgumentException 长度与 cols*rows 不符，或包含 0/1 之外的字符
     */
    public static BitSet fromBitString(String bits, int cols, int rows) {
        if (bits == null) {
            throw new IllegalArgumentException("fog bits must not be null");
        }
        if (cols <= 0 || rows <= 0) {
            throw new IllegalArgumentException("fog grid must be positive: " + cols + "x" + rows);
        }
        if (bits.length() != cols * rows) {
            throw new IllegalArgumentException("fog bits length mismatch: expect " + (cols * rows)
                    + " but got " + bits.length());
        }
        BitSet out = new BitSet(cols * rows);
        for (int i = 0; i < bits.length(); i++) {
            char ch = bits.charAt(i);
            if (ch == '1') {
                out.set(i);
            } else if (ch != '0') {
                throw new IllegalArgumentException("fog bits contain invalid char '" + ch + "' at " + i);
            }
        }
        return out;
    }
}
