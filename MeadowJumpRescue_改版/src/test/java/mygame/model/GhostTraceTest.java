package mygame.model;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;

/**
 * 幽灵轨迹与录制器：不可变拷贝、越界取帧返回 null、录制上限、冻结快照互不影响。
 */
class GhostTraceTest {

    private static GhostTrace.Sample s(int x, int y, int pose, boolean facing) {
        return new GhostTrace.Sample(x, y, pose, facing);
    }

    @Test
    void emptyTraceIsEmptyAndReturnsNullForEveryFrame() {
        GhostTrace t = GhostTrace.empty();
        assertTrue(t.isEmpty());
        assertEquals(0, t.frames());
        assertNull(t.at(0));
        assertNull(t.at(-1));
        assertSame(GhostTrace.empty(), GhostTrace.of(List.of()), "空列表返回同一个空轨迹实例");
    }

    @Test
    void atReturnsSampleByFrameIndexAndNullWhenPastTheEnd() {
        GhostTrace t = GhostTrace.of(List.of(s(10, 20, 0, false), s(11, 20, 1, true)));
        assertEquals(2, t.frames());
        assertEquals(s(10, 20, 0, false), t.at(0));
        assertEquals(s(11, 20, 1, true), t.at(1));
        assertNull(t.at(2), "幽灵跑完后返回 null");
        assertNull(t.at(-1), "负数帧号返回 null");
    }

    @Test
    void traceIsImmutableCopyOfSourceList() {
        List<GhostTrace.Sample> src = new ArrayList<>();
        src.add(s(1, 2, 0, false));
        GhostTrace t = GhostTrace.of(src);
        src.add(s(3, 4, 1, true));
        assertEquals(1, t.frames(), "构造后改动原列表不影响轨迹");
        assertThrows(UnsupportedOperationException.class, () -> t.samples().add(s(5, 6, 0, false)));
    }

    @Test
    void ofRejectsNullListAndNullSample() {
        assertThrows(IllegalArgumentException.class, () -> GhostTrace.of(null));
        List<GhostTrace.Sample> withNull = new ArrayList<>();
        withNull.add(null);
        assertThrows(IllegalArgumentException.class, () -> GhostTrace.of(withNull));
    }

    @Test
    void recorderAppendsSamplesAndFreezesIndependentTrace() {
        GhostRecorder r = new GhostRecorder();
        r.record(100, 492, 0, false);
        r.record(104, 492, 1, false);
        assertEquals(2, r.frames());

        GhostTrace frozen = r.toTrace();
        r.record(108, 492, 2, false);
        assertEquals(2, frozen.frames(), "冻结后的轨迹不受后续录制影响");
        assertEquals(3, r.frames());
        assertEquals(3, r.toTrace().frames());
    }

    @Test
    void recorderStopsAtMaxFrames() {
        GhostRecorder r = new GhostRecorder();
        for (int i = 0; i < GhostRecorder.MAX_FRAMES + 10; i++) {
            r.record(i % 800, 492, 0, false);
        }
        assertEquals(GhostRecorder.MAX_FRAMES, r.frames(), "超过上限后不再增长，防止挂机撑爆内存");
        assertFalse(r.toTrace().isEmpty());
    }
}
