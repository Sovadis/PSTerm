package ua.kpi.trpz.psterm.server.session;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import org.junit.jupiter.api.Test;
import ua.kpi.trpz.psterm.protocol.dto.OutputChunk;
import ua.kpi.trpz.psterm.protocol.dto.StreamKind;

class ScrollbackBufferTest {

    private static OutputChunk chunk(long seq, String text) {
        return new OutputChunk(seq, StreamKind.STDOUT, text);
    }

    private static long totalChars(List<OutputChunk> chunks) {
        return chunks.stream().mapToLong(c -> c.text().length()).sum();
    }

    @Test
    void keepsChunksInOrder() {
        ScrollbackBuffer buffer = new ScrollbackBuffer(10, 1000);
        buffer.append(chunk(1, "a"));
        buffer.append(chunk(2, "b"));

        assertEquals(List.of(chunk(1, "a"), chunk(2, "b")), buffer.snapshot());
    }

    @Test
    void dropsOldestWhenChunkLimitExceeded() {
        ScrollbackBuffer buffer = new ScrollbackBuffer(3, 1000);
        for (int i = 1; i <= 5; i++) {
            buffer.append(chunk(i, "x"));
        }

        List<OutputChunk> snapshot = buffer.snapshot();

        assertEquals(3, snapshot.size());
        assertEquals(3, snapshot.get(0).seq());
        assertEquals(5, snapshot.get(2).seq());
    }

    @Test
    void dropsOldestWhenCharLimitExceeded() {
        ScrollbackBuffer buffer = new ScrollbackBuffer(100, 10);
        buffer.append(chunk(1, "aaaa"));
        buffer.append(chunk(2, "bbbb"));
        buffer.append(chunk(3, "cccc"));

        List<OutputChunk> snapshot = buffer.snapshot();

        assertEquals(List.of(chunk(2, "bbbb"), chunk(3, "cccc")), snapshot);
    }

    @Test
    void oversizedChunkIsKeptAsItsTail() {
        ScrollbackBuffer buffer = new ScrollbackBuffer(100, 5);
        buffer.append(chunk(1, "0123456789"));

        assertEquals(List.of(chunk(1, "56789")), buffer.snapshot());
    }

    @Test
    void defaultLimitsMatchTheSpecification() {
        ScrollbackBuffer buffer = new ScrollbackBuffer();
        for (int i = 0; i < 6000; i++) {
            buffer.append(chunk(i, "line"));
        }

        assertEquals(5000, buffer.snapshot().size());

        ScrollbackBuffer bigText = new ScrollbackBuffer();
        for (int i = 0; i < 10; i++) {
            bigText.append(chunk(i, "z".repeat(512 * 1024)));
        }

        assertTrue(totalChars(bigText.snapshot()) <= 2 * 1024 * 1024);
    }

    @Test
    void snapshotIsACopy() {
        ScrollbackBuffer buffer = new ScrollbackBuffer(10, 100);
        buffer.append(chunk(1, "a"));
        List<OutputChunk> before = buffer.snapshot();

        buffer.append(chunk(2, "b"));

        assertEquals(1, before.size());
    }
}
