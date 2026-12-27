package mygame;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.file.Files;
import java.nio.file.Path;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/**
 * 数据目录定位测试：核心是“工作目录不是游戏目录时也能找到 audio/music 与存档位置”。
 */
class GamePathsTest {

    private static Path makeMusicDir(Path root) throws Exception {
        Path m = root.resolve("audio/music");
        Files.createDirectories(m);
        return root;
    }

    /** 工作目录本身就有 audio/music → 直接用工作目录。 */
    @Test
    void cwdWithMusicDirIsUsedDirectly(@TempDir Path tmp) throws Exception {
        makeMusicDir(tmp);
        assertEquals(tmp, GamePaths.resolveHome(tmp, null));
    }

    /** 工作目录是外层文件夹（没有 audio/music），class 位于工程 target/classes → 向上找到工程目录。 */
    @Test
    void walksUpFromCodeLocationWhenCwdIsOuterFolder(@TempDir Path tmp) throws Exception {
        Path cwd = Files.createDirectories(tmp.resolve("outer"));
        Path project = makeMusicDir(tmp.resolve("project"));
        Path classes = Files.createDirectories(project.resolve("target/classes"));
        assertEquals(project, GamePaths.resolveHome(cwd, classes));
    }

    /** class 位置是 jar 文件时按 jar 所在目录继续向上找。 */
    @Test
    void jarLocationUsesItsParentDirectory(@TempDir Path tmp) throws Exception {
        Path cwd = Files.createDirectories(tmp.resolve("outer"));
        Path project = makeMusicDir(tmp.resolve("project"));
        Files.createDirectories(project.resolve("target"));
        Path jar = Files.createFile(project.resolve("target/game.jar"));
        assertEquals(project, GamePaths.resolveHome(cwd, jar));
    }

    /** 工作目录下的一层子目录是工程目录（取不到 class 位置时的兜底）。 */
    @Test
    void findsProjectInChildDirectory(@TempDir Path tmp) throws Exception {
        Path cwd = Files.createDirectories(tmp.resolve("outer"));
        Path project = makeMusicDir(cwd.resolve("MeadowJumpRescue"));
        Files.createDirectories(cwd.resolve("other-dir"));
        assertEquals(project, GamePaths.resolveHome(cwd, null));
    }

    /** 歌单目录被删时退而选含 pom.xml 的工程目录，避免存档散落到外层。 */
    @Test
    void fallsBackToPomDirectoryWhenMusicDirMissing(@TempDir Path tmp) throws Exception {
        Path cwd = Files.createDirectories(tmp.resolve("outer"));
        Path project = Files.createDirectories(tmp.resolve("project"));
        Files.createFile(project.resolve("pom.xml"));
        Path classes = Files.createDirectories(project.resolve("target/classes"));
        assertEquals(project, GamePaths.resolveHome(cwd, classes));
    }

    /** 什么都找不到时退回工作目录（至少不会返回 null）。 */
    @Test
    void fallsBackToCwdWhenNothingFound(@TempDir Path tmp) throws Exception {
        Path cwd = Files.createDirectories(tmp.resolve("outer"));
        assertEquals(cwd, GamePaths.resolveHome(cwd, null));
    }

    /** 空参数不抛异常。 */
    @Test
    void nullArgumentsAreSafe() {
        assertNull(GamePaths.resolveHome(null, null));
    }

    /** 真实环境：无论从哪个工作目录启动，home() 下都应该能扫到 audio/music。 */
    @Test
    void realHomeContainsMusicDirectory() {
        assertTrue(Files.isDirectory(GamePaths.home().resolve("audio/music")),
                "游戏数据目录应包含 audio/music：" + GamePaths.home());
    }

    /** 相对路径按数据目录解析，绝对路径原样返回。 */
    @Test
    void resolveRelativeAndAbsolute() {
        assertEquals(GamePaths.home().resolve("coins.txt"), GamePaths.resolve(Path.of("coins.txt")));
        Path abs = Path.of(".").toAbsolutePath().resolve("x.txt");
        assertEquals(abs, GamePaths.resolve(abs));
    }
}
