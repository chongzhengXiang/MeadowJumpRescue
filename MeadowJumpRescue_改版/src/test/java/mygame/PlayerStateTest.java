/*
 * ============================================================
 *  PlayerStateTest.java —— 用 JUnit 5 测试玩家运动模型
 * ------------------------------------------------------------
 *  【测试是干什么的】
 *  写一段自动运行的代码，检查 PlayerState 的行为是否符合预期：
 *  跑左边界会被挡住、跳起来还能落回地面、冲刺会变快……
 *  以后改了代码，再跑一次测试，如果全绿说明没改坏，全红说明改出了问题。
 *
 *  【为什么这里没有窗口也能测】
 *  PlayerState 不依赖任何 Swing/AWT 界面类，纯算数学，所以测试很快、很稳。
 *
 *  【5 个测试的套路都一样】
 *  准备数据 → 调用方法 → 循环推进若干帧 → 用断言检查结果。
 * ============================================================
 */

// 声明包名，和被测类在同一个包下。
package mygame;

// 静态导入 JUnit 的断言方法：导入后可以直接写 assertEquals(...)，
// 不用每次写 Assertions.assertEquals(...)。
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

// 导入 @Test 注解，用它标记“这是一个测试方法”。
import org.junit.jupiter.api.Test;

/** 阶段一的关键功能测试：键盘驱动的运动与边界约束。 */
class PlayerStateTest {

    /**
     * 测试 1：一直向左跑，最终 x 会被限制在 0（左边界）。
     */
    @Test
    void moveLeft_whenRunningIntoLeftEdge_clampsXAtZero() {
        // 准备：创建一个 32×48 的玩家（初始在中间 x=384, y=492）。
        PlayerState player = new PlayerState(32, 48);
        // 让玩家向左走（此时 vx = -4，每帧向左移动 4 像素）。
        player.moveLeft();
        // 推进 100 帧：100 × 4 = 400 像素，从 384 出发足够撞到左边界。
        for (int i = 0; i < 100; i++) {
            player.step();
        }
        // 断言：x 应该等于 0。
        // 参数依次是：期望值、实际值、容差、失败时的提示信息。
        // 1e-9 是浮点数的误差容忍范围（double 计算可能有极小误差，不能直接 == 比较）。
        assertEquals(0.0, player.x(), 1e-9, "玩家不能越过左边界");
    }

    /**
     * 测试 2：一直向右跑，最终 x 会被限制在 WORLD_WIDTH - width（右边界）。
     */
    @Test
    void moveRight_whenRunningIntoRightEdge_clampsXAtWorldWidth() {
        PlayerState player = new PlayerState(32, 48);
        player.moveRight();
        // 推进 200 帧：200 × 4 = 800 像素，足够从中间撞到右边界。
        for (int i = 0; i < 200; i++) {
            player.step();
        }
        // 期望值是 800 - 32 = 768，这里用常量计算而不是写死 768，改世界宽度时测试不用改。
        assertEquals(PlayerState.WORLD_WIDTH - player.width(), player.x(), 1e-9,
                "玩家不能越过右边界");
    }

    /**
     * 测试 3：在地面上按跳跃，竖直速度应该变成负数（向上），并且离开地面。
     */
    @Test
    void jump_whenOnGround_setsNegativeVelocityAndLeavesGround() {
        PlayerState player = new PlayerState(32, 48);
        // 刚创建的玩家在地面上，调用 jump()。
        player.jump();
        // vy < 0 表示速度向上。
        assertTrue(player.vy() < 0, "跳跃应设置负初速");
        // 起跳后不应再算“在地面上”。
        assertFalse(player.onGround(), "起跳后应离开地面");
    }

    /**
     * 测试 4：跳起来之后一直推进，最终会落回地面，并且落地后的状态是干净的。
     */
    @Test
    void step_whenAirborne_landsBackOnGround() {
        PlayerState player = new PlayerState(32, 48);
        player.jump();
        // 推进 200 帧，远超一次跳跃所需的时间，确保一定已经落地。
        for (int i = 0; i < 200; i++) {
            player.step();
        }
        // 落回后 y 应等于 540 - 48 = 492（脚底贴地）。
        assertEquals(PlayerState.GROUND_TOP - player.height(), player.y(), 1e-9);
        // 落地后 onGround 应为 true。
        assertTrue(player.onGround(), "落回地面后 onGround 应为真");
        // 落地后竖直速度应清零。
        assertEquals(0.0, player.vy(), 1e-9);
    }

    /**
     * 测试 5：开启冲刺后，水平速度的绝对值应该比普通移动更大。
     */
    @Test
    void sprint_whenEnabled_increasesHorizontalSpeed() {
        // 对照组：普通速度向右走。
        PlayerState normal = new PlayerState(32, 48);
        normal.moveRight();

        // 实验组：先开冲刺，再向右走。
        PlayerState sprinting = new PlayerState(32, 48);
        sprinting.sprint(true);
        sprinting.moveRight();

        // Math.abs 取绝对值，避免正负号干扰，只比较速度大小：7 > 4。
        assertTrue(Math.abs(sprinting.vx()) > Math.abs(normal.vx()));
    }
}
