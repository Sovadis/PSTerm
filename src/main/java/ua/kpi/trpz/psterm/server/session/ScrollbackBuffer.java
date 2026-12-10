package ua.kpi.trpz.psterm.server.session;

import java.util.ArrayDeque;
import java.util.List;
import ua.kpi.trpz.psterm.protocol.dto.OutputChunk;

/** Кільцевий буфер виводу сесії, обмежений кількістю фрагментів і сумарною довжиною тексту. */
public final class ScrollbackBuffer {

    public static final int DEFAULT_MAX_CHUNKS = 5000;
    public static final int DEFAULT_MAX_CHARS = 2 * 1024 * 1024;

    private final int maxChunks;
    private final int maxChars;
    private final ArrayDeque<OutputChunk> chunks = new ArrayDeque<>();
    private int chars;

    public ScrollbackBuffer() {
        this(DEFAULT_MAX_CHUNKS, DEFAULT_MAX_CHARS);
    }

    public ScrollbackBuffer(int maxChunks, int maxChars) {
        this.maxChunks = maxChunks;
        this.maxChars = maxChars;
    }

    /** Додає фрагмент і витісняє найстаріші; фрагмент довший за ліміт зберігається своїм хвостом. */
    public synchronized void append(OutputChunk chunk) {
        OutputChunk stored = chunk.text().length() > maxChars
                ? new OutputChunk(chunk.seq(), chunk.stream(), chunk.text().substring(chunk.text().length() - maxChars))
                : chunk;
        chunks.addLast(stored);
        chars += stored.text().length();
        while (chunks.size() > maxChunks || chars > maxChars) {
            chars -= chunks.removeFirst().text().length();
        }
    }

    public synchronized List<OutputChunk> snapshot() {
        return List.copyOf(chunks);
    }
}
