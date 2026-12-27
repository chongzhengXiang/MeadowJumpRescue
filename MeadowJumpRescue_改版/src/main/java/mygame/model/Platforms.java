package mygame.model;

import java.util.List;

/**
 * 单向平台落地判定（表 9 / 表 12 步 6）。
 *
 * <p>四条同时成立才吸附平台顶：
 * <ol>
 *   <li>水平相交；</li>
 *   <li>上一帧脚底不高于平台顶（{@code prevY + height <= p.y}）；</li>
 *   <li>当前帧脚底不低于平台顶（{@code y + height >= p.y}）；</li>
 *   <li>竖直速度向下（{@code vy >= 0}）。</li>
 * </ol>
 * 否则视为从下方穿过。</p>
 */
public final class Platforms {

    private Platforms() {
        throw new AssertionError("Platforms is a utility class");
    }

    /** 水平方向是否与平台相交（左闭右开）。 */
    public static boolean horizontallyOver(Sprite s, GameConfig.Platform p) {
        return s.x < p.x() + p.width() && p.x() < s.x + s.width;
    }

    /** 某一点正下方是否有支撑面（地面或平台顶）。 */
    public static boolean supportedPointAt(int footX, int footY, List<GameConfig.Platform> platforms) {
        if (footY == GameConfig.GROUND_TOP) {
            return true;
        }
        if (platforms != null) {
            for (GameConfig.Platform p : platforms) {
                if (p.y() == footY && footX >= p.x() && footX < p.x() + p.width()) {
                    return true;
                }
            }
        }
        return false;
    }

    /** 精灵脚底所踩的平面（地面或平台）上、与精灵水平范围是否有支撑。 */
    public static boolean supportedAt(Sprite s, List<GameConfig.Platform> platforms) {
        int footY = s.y + s.height;
        if (footY == GameConfig.GROUND_TOP) {
            return true;
        }
        if (platforms != null) {
            for (GameConfig.Platform p : platforms) {
                if (p.y() == footY && horizontallyOver(s, p)) {
                    return true;
                }
            }
        }
        return false;
    }

    /**
     * 精灵当前脚下正站着的单向平台（脚底正好贴平台顶且水平相交）；没有则返回 null。
     * 地面不是单向平台，返回 null（不能向下穿透）。
     */
    public static GameConfig.Platform supportingPlatform(Sprite s, List<GameConfig.Platform> platforms) {
        if (s == null || platforms == null || s.y + s.height == GameConfig.GROUND_TOP) {
            return null;
        }
        int footY = s.y + s.height;
        for (GameConfig.Platform p : platforms) {
            if (p.y() == footY && horizontallyOver(s, p)) {
                return p;
            }
        }
        return null;
    }

    /**
     * 仅做单向平台落地判定（不含地面），成立时把精灵吸附到平台顶。
     *
     * @return true 表示落在某个平台上
     */
    public static boolean landOnPlatform(Sprite s, List<GameConfig.Platform> platforms) {
        if (s.vy < 0 || platforms == null) {
            return false;
        }
        int prevFoot = s.prevY + s.height;
        int foot = s.y + s.height;
        for (GameConfig.Platform p : platforms) {
            if (horizontallyOver(s, p) && prevFoot <= p.y() && foot >= p.y()) {
                s.y = p.y() - s.height;
                s.vy = 0;
                s.onGround = true;
                return true;
            }
        }
        return false;
    }

    /**
     * 完整竖直落地结算（控制器步 6 调用）：先试单向平台，再判地面，
     * 最后处理“沿平台顶行走时走出边缘”的情况。
     */
    public static void resolveVertical(Sprite s, List<GameConfig.Platform> platforms) {
        if (s.vy >= 0) {
            if (landOnPlatform(s, platforms)) {
                return;
            }
            if (s.y + s.height >= GameConfig.GROUND_TOP) {
                s.y = GameConfig.GROUND_TOP - s.height;
                s.vy = 0;
                s.onGround = true;
                return;
            }
            // 没落地：仍站在某个平台边缘内侧时才保持 grounded，走出边缘则开始下落
            if (s.vy == 0) {
                s.onGround = supportedAt(s, platforms);
            } else {
                s.onGround = false;
            }
        } else {
            s.onGround = false;
        }
    }
}
