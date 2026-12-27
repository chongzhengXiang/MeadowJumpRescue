package mygame;

import javax.swing.JFrame;
import javax.swing.SwingUtilities;
import org.slf4j.Logger;

/**
 * 入口窗口：标题栏显示版本号；改用 {@code pack()} 让画布正好 800×600。
 *
 * <p>窗口只负责装配 {@link GameScreen}（菜单 / 选关 / 游戏 / 浮层 / 结算状态机），
 * 所有绘制都在 EDT 上发生；游戏逻辑在 {@code mygame.controller.GameController}
 * 的固定帧线程里，两者只通过只读快照与输入快照交接。</p>
 */
public final class GameWindow extends JFrame {

    private static final Logger LOG = GameLogger.forClass(GameWindow.class);

    public static void main(String[] args) {
        GameLogger.setUp();
        CrashHandler.install();
        for (String arg : args) {
            if ("--debug".equals(arg)) {
                GameLogger.enableDebugConsole();
            }
        }
        SwingUtilities.invokeLater(GameWindow::new);
    }

    private GameWindow() {
        super("Meadow Jump Rescue — 改版 " + version());
        setDefaultCloseOperation(JFrame.EXIT_ON_CLOSE);
        setResizable(false);

        GameScreen screen = new GameScreen();
        add(screen);
        pack();
        setLocationRelativeTo(null);
        setVisible(true);
        LOG.info("game window opened ({}x{})", screen.getWidth(), screen.getHeight());
        screen.requestFocusInWindow();
    }

    /** 读取版本号：jar 清单里的 Implementation-Version，开发运行为 0.2-dev。 */
    public static String version() {
        String v = GameWindow.class.getPackage().getImplementationVersion();
        return v == null ? "0.2-dev" : v;
    }
}
