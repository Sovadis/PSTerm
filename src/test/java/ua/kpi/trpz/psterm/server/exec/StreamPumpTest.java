package ua.kpi.trpz.psterm.server.exec;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;

class StreamPumpTest {

    /** Віддає дані заздалегідь заданими порціями, щоб перевірити розрізання посеред маркера. */
    private static final class ChunkedStream extends InputStream {
        private final List<byte[]> chunks = new ArrayList<>();
        private int index;
        private int offset;

        ChunkedStream(String... parts) {
            for (String part : parts) {
                chunks.add(part.getBytes(StandardCharsets.UTF_8));
            }
        }

        @Override
        public int read() throws IOException {
            byte[] one = new byte[1];
            return read(one, 0, 1) < 0 ? -1 : one[0] & 0xFF;
        }

        @Override
        public int read(byte[] target, int from, int length) throws IOException {
            if (index >= chunks.size()) {
                return -1;
            }
            byte[] chunk = chunks.get(index);
            int count = Math.min(length, chunk.length - offset);
            System.arraycopy(chunk, offset, target, from, count);
            offset += count;
            if (offset == chunk.length) {
                index++;
                offset = 0;
            }
            return count;
        }
    }

    private record Captured(String text, List<String> markers) {
    }

    private static Captured pump(boolean markers, String... parts) {
        StringBuilder text = new StringBuilder();
        List<String> found = new ArrayList<>();
        new StreamPump(new ChunkedStream(parts), StandardCharsets.UTF_8, text::append, markers ? found::add : null).run();
        return new Captured(text.toString(), found);
    }

    @Test
    void crlfBecomesLf() {
        assertEquals("a\nb\n", pump(false, "a\r\nb\r\n").text());
    }

    @Test
    void crlfSplitBetweenChunksBecomesLf() {
        assertEquals("a\nb", pump(false, "a\r", "\nb").text());
    }

    @Test
    void textArrivesWithoutWaitingForNewline() {
        assertEquals("prompt> ", pump(false, "prompt> ").text());
    }

    @Test
    void markerIsRemovedAndReported() {
        Captured result = pump(true, "1\r\n<<PSTERM-END:1:0:C:\\work>>\r\n");

        assertEquals("1\n", result.text());
        assertEquals(List.of("1:0:C:\\work"), result.markers());
    }

    @Test
    void markerSplitAcrossChunksIsStillRecognised() {
        Captured result = pump(true, "out\n<<PSTE", "RM-END:2:1:C:", "\\x>", ">\r", "\nnext\n");

        assertEquals("out\nnext\n", result.text());
        assertEquals(List.of("2:1:C:\\x"), result.markers());
    }

    @Test
    void outputWithoutTrailingNewlineIsGluedToMarkerAndSeparated() {
        Captured result = pump(true, "abc<<PSTERM-END:3:0:C:\\>>\r\n");

        assertEquals("abc", result.text());
        assertEquals(List.of("3:0:C:\\"), result.markers());
    }

    @Test
    void markerLineBreakSplitAcrossChunksIsSwallowed() {
        Captured result = pump(true, "<<PSTERM-END:4>>\r", "\nafter");

        assertEquals("after", result.text());
        assertEquals(List.of("4"), result.markers());
    }

    @Test
    void severalMarkersInOneChunk() {
        Captured result = pump(true, "a\n<<PSTERM-END:1>>\nb\n<<PSTERM-END:2>>\n");

        assertEquals("a\nb\n", result.text());
        assertEquals(List.of("1", "2"), result.markers());
    }

    @Test
    void incompleteMarkerAtEndOfStreamIsPlainText() {
        Captured result = pump(true, "x<<PSTERM-EN");

        assertEquals("x<<PSTERM-EN", result.text());
        assertEquals(List.of(), result.markers());
    }

    @Test
    void markersAreIgnoredWhenDisabled() {
        assertEquals("<<PSTERM-END:1>>\n", pump(false, "<<PSTERM-END:1>>\r\n").text());
    }

    @Test
    void multiByteCharacterSplitBetweenReadsIsDecoded() {
        byte[] bytes = "ї".getBytes(StandardCharsets.UTF_8);
        StringBuilder text = new StringBuilder();
        InputStream split = new InputStream() {
            private int position;

            @Override
            public int read() {
                return position < bytes.length ? bytes[position++] & 0xFF : -1;
            }

            @Override
            public int read(byte[] target, int from, int length) {
                if (position >= bytes.length) {
                    return -1;
                }
                target[from] = bytes[position++];
                return 1;
            }
        };

        new StreamPump(split, StandardCharsets.UTF_8, text::append, null).run();

        assertEquals("ї", text.toString());
    }
}
