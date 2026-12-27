/*
 * ============================================================
 *  CrashHandler.java —— 全局异常兜底处理器
 * ------------------------------------------------------------
 *  【它解决什么问题】
 *  程序万一抛出没人处理的异常，默认只会在控制台打印一堆堆栈信息，用户看不懂。
 *  这个类在 main 里被安装一次后，任何线程抛出未捕获异常都会走到这里：
 *  先把异常完整记到日志文件，再弹一个提示框告诉用户“出问题了，详情看日志”。
 *
 *  【小白先认识两个概念】
 *  - 异常（Exception）：程序运行时出的错，比如空指针、数组越界；
 *  - 未捕获异常：抛出来后没有任何 try/catch 接住，程序默认会崩溃。
 * ============================================================
 */

// 声明包名。
package mygame;

// GraphicsEnvironment：用来判断当前环境有没有图形界面（比如服务器上通常没有）。
// JOptionPane：Swing 提供的弹窗工具。
// SwingUtilities：Swing 的线程工具类。
// Logger：SLF4J 的日志接口。
import java.awt.GraphicsEnvironment;
import javax.swing.JOptionPane;
import javax.swing.SwingUtilities;
import org.slf4j.Logger;

/**
 * 全局未捕获异常兜底：记录到日志并给出一次提示，不尝试"假装没发生"。
 *
 * implements Thread.UncaughtExceptionHandler：
 * 实现 JDK 提供的“线程未捕获异常处理器”接口，必须实现 uncaughtException 方法。
 * 这样 JVM 在异常没人接住时，就会回调我们的方法。
 */
public final class CrashHandler implements Thread.UncaughtExceptionHandler {

    // 本类的日志记录器，名字是 "mygame.CrashHandler"。
    private static final Logger LOG = GameLogger.forClass(CrashHandler.class);

    /** 私有构造器：外部不需要 new 它，用静态方法 install() 即可。 */
    private CrashHandler() {
    }

    /**
     * 把自己安装成“默认的全局异常处理器”。
     * 在 GameWindow.main 里、创建窗口之前调用一次。
     */
    public static void install() {
        // Thread.setDefaultUncaughtExceptionHandler(...) 是 JDK 的静态方法：
        // 给所有线程设置默认的异常处理器。之后任何线程抛出未捕获异常，都会回调这个对象。
        Thread.setDefaultUncaughtExceptionHandler(new CrashHandler());
        LOG.info("crash handler installed for all threads");
    }

    /**
     * 发生未捕获异常时，JVM 会自动调用这个方法。
     *
     * @param thread  出异常的那个线程
     * @param problem 抛出的异常对象
     */
    @Override
    public void uncaughtException(Thread thread, Throwable problem) {
        // 先把异常完整记录到日志（包括堆栈信息，方便事后排查）。
        // {} 是占位符，会被 thread.getName() 替换；
        // 最后一个参数传异常对象时，日志框架会自动打印完整堆栈。
        LOG.error("UNCAUGHT exception on thread {}", thread.getName(), problem);

        // 如果当前是没有图形界面的环境（比如 CI 服务器、Docker 容器），
        // 就不要尝试弹窗了，直接结束，避免弹窗本身又抛新异常。
        if (GraphicsEnvironment.isHeadless()) {
            return;
        }

        // 有图形界面时，弹一个错误提示框。
        try {
            // 即使是处理异常，也要遵守 Swing 的线程规则：
            // 用 invokeLater 把“弹窗”这件事交给 EDT（事件派发线程）去执行。
            SwingUtilities.invokeLater(() -> JOptionPane.showMessageDialog(
                    null, // 没有父窗口
                    "The game hit an unexpected problem.\n\n"
                            + problem.getClass().getSimpleName() // 异常类名，例如 NullPointerException
                            + "\n\nDetails are in logs/game.log.",
                    "Something went wrong", // 弹窗标题
                    JOptionPane.ERROR_MESSAGE)); // 弹窗类型：错误图标
        } catch (RuntimeException e) {
            // “兜底的兜底”：如果连弹窗都失败了，至少把这件事记到日志里，
            // 不能让处理异常的过程自己再崩一次。
            LOG.error("could not even show the crash dialog", e);
        }
    }
}
