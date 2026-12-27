package mygame.model;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/** 三种非关卡模式的最高记录：严格更优才刷新、坏档隔离、持久化。 */
class ModeRecordsTest {

    @TempDir
    Path tempDir;

    @Test
    void firstScoreCreatesRecordAndOnlyStrictlyBetterUpdates() {
        ModeRecords records = new ModeRecords(tempDir);
        assertEquals(0, records.best(GameMode.TIMED));
        // 首局即建档，算新纪录
        assertTrue(records.submit(GameMode.TIMED, 5));
        assertEquals(5, records.best(GameMode.TIMED));
        // 相等不算新纪录，也不改写
        assertFalse(records.submit(GameMode.TIMED, 5));
        // 更差不算
        assertFalse(records.submit(GameMode.TIMED, 3));
        assertEquals(5, records.best(GameMode.TIMED));
        // 更好才刷新
        assertTrue(records.submit(GameMode.TIMED, 7));
        assertEquals(7, records.best(GameMode.TIMED));
    }

    @Test
    void recordsAreSeparatedPerMode() {
        ModeRecords records = new ModeRecords(tempDir);
        assertTrue(records.submit(GameMode.TIMED, 10));
        assertTrue(records.submit(GameMode.SURVIVAL, 25));
        assertTrue(records.submit(GameMode.ENDLESS, 99));
        assertEquals(10, records.best(GameMode.TIMED));
        assertEquals(25, records.best(GameMode.SURVIVAL));
        assertEquals(99, records.best(GameMode.ENDLESS));
        assertEquals("record-timed.txt", records.fileOf(GameMode.TIMED).getFileName().toString());
        assertEquals("record-survival.txt", records.fileOf(GameMode.SURVIVAL).getFileName().toString());
        assertEquals("record-endless.txt", records.fileOf(GameMode.ENDLESS).getFileName().toString());
        try {
            records.best(GameMode.LEVELS);
            throw new AssertionError("LEVELS should not have plain record");
        } catch (IllegalArgumentException expected) {
            // ok
        }
    }

    @Test
    void recordsPersistAcrossInstances() {
        ModeRecords first = new ModeRecords(tempDir);
        first.submit(GameMode.TIMED, 13);
        first.submit(GameMode.SURVIVAL, 47);
        first.submit(GameMode.ENDLESS, 200);

        ModeRecords second = new ModeRecords(tempDir);
        assertEquals(13, second.best(GameMode.TIMED));
        assertEquals(47, second.best(GameMode.SURVIVAL));
        assertEquals(200, second.best(GameMode.ENDLESS));
    }

    @Test
    void corruptRecordFileIsQuarantined() throws IOException {
        Files.writeString(tempDir.resolve("record-timed.txt"), "broken", StandardCharsets.UTF_8);
        ModeRecords records = new ModeRecords(tempDir);
        assertEquals(0, records.best(GameMode.TIMED));
        assertFalse(Files.exists(tempDir.resolve("record-timed.txt")));
        assertTrue(Files.exists(tempDir.resolve("record-timed.txt.corrupt")));
        // 坏档后仍可正常建档
        assertTrue(records.submit(GameMode.TIMED, 4));
        assertEquals(4, records.best(GameMode.TIMED));
    }

    @Test
    void zeroScoreFirstRoundStillRecorded() {
        ModeRecords records = new ModeRecords(tempDir);
        assertTrue(records.submit(GameMode.TIMED, 0), "无历史文件时首局 0 分也算建档");
        assertFalse(records.submit(GameMode.TIMED, 0), "之后相等成绩不算新纪录");
        assertEquals(0, records.best(GameMode.TIMED));
    }
}
