package mygame.view;

import java.awt.Graphics2D;
import java.awt.Color;
import mygame.controller.FrameSnapshot;
import mygame.model.Player;

/**
 * 皮肤特效绘制（视图层）：星尘拖尾、飘雪、金币光点、喷口电弧、残影身法。
 *
 * <p>全部特效都是"帧号 → 像素"的无状态纯函数：用确定性哈希把粒子生命周期
 * （周期、起点、漂移、淡出）算出来，不占模型粒子槽、不写任何字段、不影响碰撞与判定。
 * 同一帧号重复绘制结果完全一致，暂停 / 重开 / 结算浮层垫底图都不会留下残留。</p>
 */
public final class SkinFx {

    private SkinFx() {
        throw new AssertionError("SkinFx is a utility class");
    }

    // ===================== 对外入口 =====================

    /** 玩家身后层（在 {@link PlayerArt#draw} 之前调用）：尾焰、残影。 */
    public static void drawBehind(Graphics2D g, FrameSnapshot snap, Skin skin) {
        if (snap == null || skin == null) {
            return;
        }
        FrameSnapshot.PlayerView pv = snap.player();
        long f = snap.frameIndex();
        switch (skin.effect()) {
            case THRUSTER -> drawJet(g, pv, f);
            case AFTERIMAGE -> drawAfterimage(g, pv, skin, f);
            default -> {
                // 其它特效全部画在身前层
            }
        }
    }

    /** 玩家身周 / 身前层（在 {@link PlayerArt#draw} 之后调用）：星尘、雪花、金币光点、电弧、烟丝。 */
    public static void drawFront(Graphics2D g, FrameSnapshot snap, Skin skin) {
        if (snap == null || skin == null) {
            return;
        }
        FrameSnapshot.PlayerView pv = snap.player();
        long f = snap.frameIndex();
        switch (skin.effect()) {
            case STARDUST -> drawStardust(g, pv, f);
            case SNOWFALL -> drawSnowfall(g, pv, f);
            case GOLD_SPARK -> drawGoldSpark(g, pv, f);
            case THRUSTER -> drawMechSparks(g, pv, f);
            case AFTERIMAGE -> drawNinjaWisps(g, pv, f);
            default -> {
                // NONE：默认皮肤不发任何粒子，保持原始像素画面
            }
        }
    }

    /**
     * 换肤页展示台特效（卡片内小舞台）：在浅色展示框里播放该皮肤的常驻氛围特效，
     * 全部限制在 {@code [left, left+w) × [top, top+h)} 内（调用方已做圆角裁剪）。
     *
     * @param left   展示台左边界
     * @param top    展示台上边界
     * @param w      展示台宽
     * @param h      展示台高
     * @param cx     小兔中心 x（也是脚边特效的基准）
     * @param floorY 站立面 y（残影 / 光点升起的基准线）
     * @param tick   动画时刻（毫秒刻度即可，内部换算成秒）
     */
    public static void drawShowcase(Graphics2D g, int left, int top, int w, int h,
                                    int cx, int floorY, long tick, Skin skin) {
        if (skin == null || w <= 0 || h <= 0) {
            return;
        }
        float sec = tick / 60f;
        switch (skin.effect()) {
            case STARDUST -> {
                for (int i = 0; i < 10; i++) {
                    int x = left + Math.round(hash(i, 1) * (w - 8)) + 2;
                    int y = top + Math.round(hash(i, 2) * (h - 14)) + 2;
                    float pulse = 0.5f + 0.5f * (float) Math.sin(sec * 2.6 + i * 1.7);
                    int rgb = switch (i % 3) {
                        case 0 -> 0xFFF3C4;
                        case 1 -> 0xF2A6E6;
                        default -> 0xB99CFF;
                    };
                    drawSpark(g, x, y, pulse > 0.55f, rgb, 0.18f + 0.6f * pulse);
                }
            }
            case SNOWFALL -> {
                for (int i = 0; i < 12; i++) {
                    float speed = 16f + (i % 4) * 7f;
                    float yOff = (sec * speed + i * 29f) % (h + 8);
                    int x = left + Math.round(hash(i, 11) * (w - 8)) + 2
                            + Math.round((float) Math.sin(sec * 1.7 + i * 0.9) * 4f);
                    int y = top + Math.round(yOff) - 4;
                    int rgb = i % 3 == 0 ? 0xFFFFFF : (i % 3 == 1 ? 0xD8ECFF : 0xBFE0FF);
                    drawFlake(g, x, y, i % 4 == 0, rgb, 0.85f);
                }
            }
            case GOLD_SPARK -> {
                for (int i = 0; i < 9; i++) {
                    float t = (sec * 0.42f + i * 0.13f) % 1f;
                    int x = cx + Math.round((hash(i, 3) - 0.5f) * w * 0.62f);
                    int y = Math.round(floorY + 6 - t * (floorY - top + 14));
                    float fade = Math.min(1f, t / 0.14f) * (1f - t) * 0.95f;
                    if (i % 3 == 0) {
                        drawMiniCoin(g, x, y, fade);
                    } else {
                        drawSpark(g, x, y, i % 2 == 0, i % 2 == 0 ? 0xFFD75A : 0xFFF3B0, fade);
                    }
                }
            }
            case THRUSTER -> {
                // 待机时脚边电源微光 + 地面偶发小电弧 + 少量上浮青色光点
                float pulse = 0.35f + 0.35f * (float) Math.sin(sec * 5.0);
                g.setColor(withAlpha(0x6FE0F8, pulse));
                g.fillRect(cx - 16, floorY - 2, 32, 2);
                g.setColor(withAlpha(0xE8FDFF, pulse * 0.9f));
                g.fillRect(cx - 8, floorY - 2, 16, 2);
                int cycle = (int) (sec * 1.4f);
                int phase = (int) ((sec * 1.4f - cycle) * 26f);
                if (phase < 5) {
                    int x0 = cx - 26 + (int) (hash(cycle, 2) * 14);
                    int len = 12 + (int) (hash(cycle, 3) * 12);
                    g.setColor(withAlpha(0xC8FAFF, 0.9f - phase * 0.14f));
                    for (int k = 0; k < 4; k++) {
                        int x = x0 + k * len / 4;
                        int y = floorY - 2 + ((k % 2 == 0) ? -2 : 0);
                        g.fillRect(x, y, Math.max(2, len / 4), 2);
                    }
                }
                for (int i = 0; i < 4; i++) {
                    float t = (sec * 0.35f + i * 0.25f) % 1f;
                    int x = cx + Math.round((hash(i, 6) - 0.5f) * w * 0.5f);
                    int y = Math.round(floorY - 4 - t * 34f);
                    drawSpark(g, x, y, false, i % 2 == 0 ? 0x8FF0FF : 0xFFD98A, (1f - t) * 0.75f);
                }
            }
            case AFTERIMAGE -> {
                for (int i = 0; i < 6; i++) {
                    float t = (sec * 0.55f + i * 0.17f) % 1f;
                    int x = Math.round(cx - 14 - t * 56f + (hash(i, 8) - 0.5f) * 10f);
                    int y = Math.round(floorY - 14 - hash(i, 9) * 56f - t * 6f);
                    float fade = Math.min(1f, t / 0.2f) * (1f - t) * 0.8f;
                    drawSpark(g, x, y, i == 0, i % 2 == 0 ? 0xE8556E : 0x9AA8E8, fade);
                }
            }
            default -> {
                // NONE：默认皮肤展示台不加粒子
            }
        }
    }

    // ===================== 各特效实现 =====================

    /** 尾焰：腾空时脚下喷出的像素火舌（画在角色身后）。 */
    private static void drawJet(Graphics2D g, FrameSnapshot.PlayerView pv, long f) {
        if (pv.onGround()) {
            return;
        }
        int cx = pv.x() + 16;
        int baseY = pv.y() + 46;
        int len = 10 + (int) (hash((int) (f / 2), 3) * 8);
        for (int k = 0; k < len; k += 2) {
            float t = k / (float) len;
            int w = Math.max(2, 8 - (k / 3) * 2);
            int rgb = t < 0.3f ? 0xE8FDFF : (t < 0.62f ? 0x6FE0F8 : 0x2F8FE0);
            float a = 0.9f - t * 0.62f;
            int wob = (int) Math.round(Math.sin(f * 0.9 + k * 0.8) * 1.6);
            g.setColor(withAlpha(rgb, a));
            g.fillRect(cx - w / 2 + wob, baseY + k, w, 2);
        }
        g.setColor(withAlpha(0xFFFFFF, 0.85f));
        g.fillRect(cx - 2, baseY + 2, 4, 4);
    }

    /** 残影：跑动 / 腾空时身后留三帧半透明剪影 + 两道绯色速度线。 */
    private static void drawAfterimage(Graphics2D g, FrameSnapshot.PlayerView pv, Skin skin, long f) {
        if (!moving(pv)) {
            return;
        }
        Player.Pose pose = Player.Pose.values()[pv.pose()];
        int dir = pv.facingLeft() ? 1 : -1;   // 残影落在身后
        for (int k = 1; k <= 3; k++) {
            int dx = dir * (k * 7 + (int) (hash((int) (f / 3), k) * 2));
            float a = 0.30f - k * 0.075f;
            PlayerArt.drawSilhouette(g, pv.x() + dx, pv.y(), pose, pv.facingLeft(), a,
                    0x8C9CE8, skin, f - k * 2L);
        }
        int cx = pv.x() + 16;
        for (int i = 0; i < 2; i++) {
            int y = pv.y() + 16 + i * 14;
            int len = 14 + i * 6;
            int off = (int) ((f * 5 + i * 9) % 20);
            int x0 = cx + dir * (18 + off);
            g.setColor(withAlpha(0xE8556E, 0.42f - off * 0.015f));
            g.fillRect(x0, y, len, 2);
        }
    }

    /** 星尘拖尾：身后拉出的紫 / 粉 / 金三色星点 + 身周两颗呼吸高光。 */
    private static void drawStardust(Graphics2D g, FrameSnapshot.PlayerView pv, long f) {
        int cx = pv.x() + 16;
        int cy = pv.y() + 22;
        boolean mv = moving(pv);
        int dir = pv.facingLeft() ? 1 : -1;
        for (int i = 0; i < 8; i++) {
            int period = 30 + i * 5;
            long gtime = f + i * 13L;
            int age = (int) (gtime % period);
            long round = gtime / period;
            float t = age / (float) period;
            int seed = (int) (round * 31L + i * 7L);
            float r1 = hash(seed, 1);
            float r2 = hash(seed, 2);
            float trail = mv ? 34f : 14f;
            int x = Math.round(cx + dir * (4 + t * trail + r1 * 8f));
            int y = Math.round(cy - 8 + (r2 - 0.5f) * 26f - t * (mv ? 6f : 14f)
                    + (float) Math.sin(t * 6.0 + i) * 2f);
            float fade = Math.min(1f, t / 0.15f) * (1f - t);
            int rgb = switch ((int) (hash(seed, 3) * 3f)) {
                case 0 -> 0xFFF0B8;
                case 1 -> 0xF2A6E6;
                default -> 0xB99CFF;
            };
            drawSpark(g, x, y, i % 2 == 0, rgb, fade * 0.95f);
        }
        for (int i = 0; i < 2; i++) {
            double wave = 0.5 + 0.5 * Math.sin(Math.toRadians(f * 3.2 + i * 140));
            int x = cx + (int) Math.round(Math.cos(Math.toRadians(f * 2.1 + i * 150)) * 18);
            int y = pv.y() + 8 + i * 12 + (int) Math.round(Math.sin(Math.toRadians(f * 2.6 + i * 90)) * 5);
            drawSpark(g, x, y, wave > 0.55, i == 0 ? 0xFFF3C4 : 0xE2A8FF,
                    0.35f + 0.5f * (float) wave);
        }
    }

    /** 飘雪：身周 10 片雪花匀速下落 + 左右轻摆；落地时脚边零星霜点。 */
    private static void drawSnowfall(Graphics2D g, FrameSnapshot.PlayerView pv, long f) {
        final int spanW = 88;
        final int spanH = 86;
        int left = pv.x() - 28;
        int top = pv.y() - 26;
        for (int i = 0; i < 10; i++) {
            int speedPct = 38 + (i % 4) * 14;
            long shifted = f * speedPct / 100 + i * 23L;
            int yOff = (int) (shifted % spanH);
            float sway = (float) Math.sin(Math.toRadians(f * 2.4 + i * 67)) * (3 + (i % 3) * 2);
            int x = left + (int) (hash(i, 11) * spanW) + Math.round(sway);
            int y = top + yOff;
            int rgb = i % 3 == 0 ? 0xFFFFFF : (i % 3 == 1 ? 0xD8ECFF : 0xBFE0FF);
            float a = 0.85f * Math.min(1f, yOff / 8f) * Math.min(1f, (spanH - yOff) / 10f);
            drawFlake(g, x, y, i % 3 == 0, rgb, a);
        }
        if (pv.onGround()) {
            int tickBucket = (int) (f / 10);
            int n = tickBucket % 3;
            int fy = pv.y() + 46;
            for (int i = 0; i < n; i++) {
                int x = pv.x() + 4 + i * 12 + (int) (hash(i, tickBucket) * 6);
                g.setColor(withAlpha(0xE8F6FF, 0.75f));
                g.fillRect(x, fy, 2, 2);
            }
        }
    }

    /** 金币光点：脚边升起的小金币与金色星芒，到顶淡出后换下一轮。 */
    private static void drawGoldSpark(Graphics2D g, FrameSnapshot.PlayerView pv, long f) {
        int cx = pv.x() + 16;
        int base = pv.y() + 46;
        for (int i = 0; i < 9; i++) {
            int period = 36 + i * 6;
            long gtime = f + i * 11L;
            int age = (int) (gtime % period);
            long round = gtime / period;
            float t = age / (float) period;
            int seed = (int) (round * 37L + i * 5L);
            int x = Math.round(cx + (hash(seed, 3) - 0.5f) * 48f);
            int y = Math.round(base - t * (26f + hash(seed, 4) * 20f));
            float fade = Math.min(1f, t / 0.12f) * (1f - t);
            if (i % 3 == 0) {
                drawMiniCoin(g, x, y, fade);
            } else {
                drawSpark(g, x, y, i % 2 == 0, i % 2 == 0 ? 0xFFD75A : 0xFFF3B0, fade * 0.95f);
            }
        }
    }

    /** 机械小兔：胸口电源微光 + 地面周期电弧 + 跑动脚下的火星。 */
    private static void drawMechSparks(Graphics2D g, FrameSnapshot.PlayerView pv, long f) {
        int cx = pv.x() + 16;
        int feet = pv.y() + 46;
        boolean mv = moving(pv);
        int dir = pv.facingLeft() ? 1 : -1;

        float pulse = 0.45f + 0.45f * (float) Math.sin(Math.toRadians(f * 7));
        g.setColor(withAlpha(0x8FF0FF, pulse));
        g.fillRect(cx + 6, pv.y() + 13, 2, 2);

        int phase = (int) ((f + 6) % 24);
        if (pv.onGround() && phase < 6) {
            int seed = (int) (f / 24);
            int y0 = feet + 1;
            int x0 = pv.x() + 2 + (int) (hash(seed, 2) * 8);
            int len = 14 + (int) (hash(seed, 3) * 10);
            g.setColor(withAlpha(0xC8FAFF, 0.95f));
            int prevY = y0;
            for (int k = 0; k < 5; k++) {
                int x = x0 + k * len / 5;
                int y = y0 + ((k % 2 == 0) ? 0 : -2) + (int) (hash(seed + k, 5) * 3) - 1;
                g.fillRect(x, y, Math.max(2, len / 5), 2);
                if (k > 0) {
                    int yy = Math.min(y, prevY);
                    g.fillRect(x, yy, 2, Math.abs(y - prevY) + 2);
                }
                prevY = y;
            }
        }

        if (pv.onGround() && mv) {
            for (int i = 0; i < 4; i++) {
                int period = 10 + i * 3;
                long gtime = f + i * 7L;
                int age = (int) (gtime % period);
                long round = gtime / period;
                float t = age / (float) period;
                int seed = (int) (round * 13L + i * 3L);
                int x = cx + dir * (6 + (int) (t * 18f)) + (int) ((hash(seed, 1) - 0.5f) * 14f);
                int y = feet - (int) (t * 10f) + 2;
                int rgb = i % 2 == 0 ? 0xFFD98A : 0x8FF0FF;
                drawSpark(g, x, y, false, rgb, (1f - t) * 0.85f);
            }
        }
    }

    /** 忍者烟丝：身后飘散的绯红 / 靛蓝碎点。 */
    private static void drawNinjaWisps(Graphics2D g, FrameSnapshot.PlayerView pv, long f) {
        int cx = pv.x() + 16;
        int cy = pv.y() + 24;
        boolean mv = moving(pv);
        int dir = pv.facingLeft() ? 1 : -1;
        for (int i = 0; i < 5; i++) {
            int period = 22 + i * 4;
            long gtime = f + i * 9L;
            int age = (int) (gtime % period);
            long round = gtime / period;
            float t = age / (float) period;
            int seed = (int) (round * 19L + i * 3L);
            float r = hash(seed, 4);
            int x = Math.round(cx + dir * (8 + t * (mv ? 26f : 12f)) + (r - 0.5f) * 10f);
            int y = Math.round(cy + (hash(seed, 5) - 0.5f) * 28f - t * 6f);
            float a = Math.min(1f, t / 0.2f) * (1f - t) * 0.8f;
            int rgb = i % 2 == 0 ? 0xE8556E : 0x9AA8E8;
            drawSpark(g, x, y, i == 0, rgb, a);
        }
    }

    // ===================== 绘制原语与工具 =====================

    /** 玩家是否在运动（跑动姿态或腾空）。 */
    private static boolean moving(FrameSnapshot.PlayerView pv) {
        int p = pv.pose();
        return !pv.onGround()
                || p == Player.Pose.RUN_A.ordinal()
                || p == Player.Pose.RUN_B.ordinal();
    }

    /**
     * 像素星芒：2×2 实心核心；{@code big} 时向上下左右各伸 2px 十字光芒。
     *
     * @param alpha 0..1 透明度（低于 0.03 直接跳过）
     */
    private static void drawSpark(Graphics2D g, int x, int y, boolean big, int rgb, float alpha) {
        if (alpha <= 0.03f) {
            return;
        }
        g.setColor(withAlpha(rgb, alpha));
        g.fillRect(x, y, 2, 2);
        if (big) {
            g.setColor(withAlpha(rgb, alpha * 0.7f));
            g.fillRect(x - 2, y, 2, 2);
            g.fillRect(x + 2, y, 2, 2);
            g.fillRect(x, y - 2, 2, 2);
            g.fillRect(x, y + 2, 2, 2);
        }
    }

    /** 像素雪花：2×2 核心；{@code big} 时上下左右再补 4 个小臂（十字雪晶）。 */
    private static void drawFlake(Graphics2D g, int x, int y, boolean big, int rgb, float alpha) {
        if (alpha <= 0.03f) {
            return;
        }
        g.setColor(withAlpha(rgb, alpha));
        g.fillRect(x, y, 2, 2);
        if (big) {
            g.setColor(withAlpha(rgb, alpha * 0.6f));
            g.fillRect(x - 2, y, 2, 2);
            g.fillRect(x + 2, y, 2, 2);
            g.fillRect(x, y - 2, 2, 2);
            g.fillRect(x, y + 2, 2, 2);
        }
    }

    /** 4×6 像素小金币：暗金边 + 亮金面 + 高光点。 */
    private static void drawMiniCoin(Graphics2D g, int x, int y, float alpha) {
        if (alpha <= 0.03f) {
            return;
        }
        g.setColor(withAlpha(0xC98A1E, alpha));
        g.fillRect(x, y, 4, 6);
        g.setColor(withAlpha(0xFFD75A, alpha));
        g.fillRect(x + 1, y + 1, 2, 4);
        g.setColor(withAlpha(0xFFF3B0, alpha));
        g.fillRect(x + 1, y + 1, 1, 2);
    }

    /** RGB 转带透明度 Color（alpha 夹在 0..1）。 */
    private static Color withAlpha(int rgb, float alpha) {
        float a = Math.max(0f, Math.min(1f, alpha));
        return new Color((rgb >> 16) & 0xFF, (rgb >> 8) & 0xFF, rgb & 0xFF, Math.round(a * 255f));
    }

    /** 确定性哈希：同一 (a, b) 恒得 [0, 1) 伪随机数（不依赖 Random 状态）。 */
    private static float hash(int a, int b) {
        int h = a * 0x9E3779B1 + b * 0x85EBCA6B;
        h ^= h >>> 15;
        h *= 0x2C1B3C6D;
        h ^= h >>> 12;
        h *= 0x297A2D39;
        h ^= h >>> 15;
        return (h & 0xFFFFFF) / (float) 0x1000000;
    }
}
