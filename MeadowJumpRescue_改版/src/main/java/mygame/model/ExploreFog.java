package mygame.model;

import java.util.BitSet;

/**
 * 探索闯关「小地图 + 迷雾」的格网模型（纯逻辑，不涉及绘制与存档 IO）。
 *
 * <p>探索粒度：{@link #CELL} 世界像素一格，横向 160px 一格（一屏 800px 正好 5 格），
 * 纵向同样 160px 一格（高 600px 共 4 行）。玩家当前视野覆盖的格子与玩家中心所在格
 * 一旦被看到就永久点亮（本局内与跨会话存档都保留）。</p>
 *
 * <p>位图编码：位下标为 {@code row * cols + col}（行优先，从左上往右下），存档时写成
 * 长度 {@code cols * rows} 的 '0'/'1' 字符串，便于人工排查坏档。</p>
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
     * 把「当前视野覆盖的格子」与「玩家中心所在格」并入已探索位图。
     *
     * @param fog            已探索位图（原地修改）
     * @param worldWidth     世界宽度
     * @param camX           相机左边界世界坐标
     * @param playerCenterX  玩家中心世界 x
     * @param playerCenterY  玩家中心世界 y
     * @return 是否有新格子被点亮
     */
    public static boolean markVisible(BitSet fog, int worldWidth, int camX,
                                      int playerCenterX, int playerCenterY) {
        if (fog == null) {
            return false;
        }
        int cols = cols(worldWidth);
        int rows = rows();
        boolean changed = false;
        int viewLeft = Math.max(0, Math.min(worldWidth - 1, camX));
        int viewRight = Math.max(0, Math.min(worldWidth - 1, camX + GameConfig.WORLD_WIDTH - 1));
        int c0 = colOf(viewLeft, worldWidth);
        int c1 = colOf(viewRight, worldWidth);
        for (int c = c0; c <= c1; c++) {
            for (int r = 0; r < rows; r++) {
                int i = indexOf(c, r, cols);
                if (!fog.get(i)) {
                    fog.set(i);
                    changed = true;
                }
            }
        }
        int pi = indexOf(colOf(playerCenterX, worldWidth), rowOf(playerCenterY), cols);
        if (!fog.get(pi)) {
            fog.set(pi);
            changed = true;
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
