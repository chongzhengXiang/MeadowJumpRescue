/*
 * ============================================================
 *  GameLogger.java —— 日志工具类（对 SLF4J 的一层薄封装）
 * ------------------------------------------------------------
 *  【它解决什么问题】
 *  程序运行时的信息（启动、报错等）要记下来，方便排查问题，这就是“日志”。
 *  这个类把“拿日志记录器”的动作收拢成一个入口，业务代码不需要直接接触日志实现。
 *
 *  【小白先认识三个词】
 *  - SLF4J：日志“门面”（接口规范），业务代码只依赖它；
 *  - Log4j2：真正干活的日志“实现”，负责把日志写到控制台和文件；
 *  - log4j2.xml：日志的配置文件，决定日志写到哪、什么级别以上才输出。
 * ============================================================
 */

// 声明包名。
package mygame;

// 导入 SLF4J 的 Logger（日志记录器接口）和 LoggerFactory（用来获取记录器的工厂）。
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * 日志门面（第一版基线）。
 *
 * 保留原 1.0 的三个入口 setUp() / get() / forClass()，内部改用 SLF4J，
 * 由 Log4j2 提供实现。配置见 src/main/resources/log4j2.xml：
 * 控制台只输出 WARN 以上，logs/game.log 记录 DEBUG 以上。
 *
 * 【注意】上面这句注释是历史说明，和实际配置并不完全一致：
 * log4j2.xml 里 mygame 这个 Logger 的级别是 debug，而且同时挂了 Console 和 File，
 * 所以实际运行时游戏日志在控制台也能看到。学习时以 XML 配置为准。
 */
public final class GameLogger {

    // 日志记录器的名字，必须和 log4j2.xml 里 <Logger name="mygame" ...> 完全一致，
    // 否则配置文件里的规则不会作用到本项目的日志上。
    public static final String NAME = "mygame";

    // 记录“是否已经初始化过”，防止 setUp() 被重复执行。
    // boolean 字段默认值是 false。
    private static boolean configured;

    /**
     * 私有构造器：不让外部 new GameLogger()。
     * 因为所有方法都是 static（静态的），根本不需要创建对象，
     * 加上 private 是为了明确告诉别人“这个类是工具类，不是用来 new 的”。
     */
    private GameLogger() {
        // 工具类，不实例化
    }

    /**
     * 初始化日志系统。
     *
     * synchronized 表示同一时刻只允许一个线程进入这个方法，防止多线程同时初始化。
     * 方法里用 configured 标志保证“不管调用多少次，真正的初始化只做一次”，这叫幂等。
     */
    public static synchronized void setUp() {
        // 如果已经初始化过，就直接返回，不再重复。
        if (configured) {
            return;
        }
        // 先把标志置为 true，再打日志。
        // 顺序很重要：如果先打日志再置标志，日志流程里万一又调用 setUp() 就会死循环。
        configured = true;
        // 获取名为 "mygame" 的记录器并打一条 INFO 级别的日志。
        LoggerFactory.getLogger(NAME).info("logging ready (SLF4J + Log4j2)");
    }

    /** 获取通用的日志记录器（名字是 "mygame"）。获取前会确保已经初始化。 */
    public static Logger get() {
        setUp();
        return LoggerFactory.getLogger(NAME);
    }

    /**
     * 按类获取日志记录器。
     * 传入 GameWindow.class 时，记录器名字是 "mygame.GameWindow"，
     * 这样日志输出时能看出是哪一类打印的。
     *
     * @param type 要打日志的类，例如 GameScreen.class
     */
    public static Logger forClass(Class<?> type) {
        setUp();
        // type.getSimpleName() 只取类名，不带包名，例如 "GameWindow"。
        return LoggerFactory.getLogger(NAME + "." + type.getSimpleName());
    }

    /**
     * 兼容旧调用的方法：日志级别现在由 log4j2.xml 控制，
     * 这里并不会真的改变级别，只是打一句提示。
     */
    public static void enableDebugConsole() {
        get().info("--debug: set <Logger name=\"mygame\" level=\"debug\"> in log4j2.xml");
    }

    /**
     * 也是为了兼容旧接口保留的方法，永远返回 true。
     * 源码里没有任何地方调用它，属于后续可以清理掉的“历史遗留”。
     */
    public static boolean isConfiguredFromFile() {
        return true;
    }
}
