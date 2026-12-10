package ua.kpi.trpz.psterm.server.exec;

import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.Reader;
import java.nio.charset.Charset;
import java.util.function.Consumer;

/**
 * Читає потік процесу і віддає текст порціями одразу після надходження (не чекаючи кінця рядка).
 * Перетворює CRLF на LF; за потреби виділяє маркери завершення команди {@code <<PSTERM-END:...>>}:
 * вони ніколи не потрапляють у текст.
 */
final class StreamPump implements Runnable {

    static final String MARKER_START = "<<PSTERM-END:";
    static final String MARKER_END = ">>";

    private final Reader reader;
    private final Consumer<String> text;
    private final Consumer<String> marker;
    private final StringBuilder pending = new StringBuilder();
    private boolean skipLineBreak;

    /** @param marker приймач вмісту маркера (між «&lt;&lt;PSTERM-END:» і «&gt;&gt;»); {@code null} вимикає пошук маркерів */
    StreamPump(InputStream in, Charset charset, Consumer<String> text, Consumer<String> marker) {
        this.reader = new InputStreamReader(in, charset);
        this.text = text;
        this.marker = marker;
    }

    @Override
    public void run() {
        char[] buffer = new char[8192];
        try {
            int count;
            while ((count = reader.read(buffer)) >= 0) {
                pending.append(buffer, 0, count);
                drain(false);
            }
        } catch (IOException ignored) {
            // потік закрито разом із процесом
        }
        drain(true);
    }

    private void drain(boolean endOfStream) {
        while (pending.length() > 0) {
            if (skipLineBreak && skipLeadingLineBreak()) {
                continue;
            }
            int start = marker == null ? -1 : pending.indexOf(MARKER_START);
            if (start < 0) {
                emit(pending.length() - (endOfStream ? 0 : heldTail()));
                return;
            }
            int end = pending.indexOf(MARKER_END, start + MARKER_START.length());
            if (end < 0) {
                emit(endOfStream ? pending.length() : start);
                return;
            }
            emit(start);
            marker.accept(pending.substring(MARKER_START.length(), end - start));
            pending.delete(0, end - start + MARKER_END.length());
            skipLineBreak = true;
        }
    }

    /** Після маркера пропускає завершення його рядка; {@code true}, якщо щось було пропущено. */
    private boolean skipLeadingLineBreak() {
        char first = pending.charAt(0);
        if (first == '\r') {
            pending.deleteCharAt(0);
            return true;
        }
        if (first == '\n') {
            pending.deleteCharAt(0);
        }
        skipLineBreak = false;
        return first == '\n';
    }

    /** Довжина хвоста, який ще може виявитися початком маркера або половиною CRLF. */
    private int heldTail() {
        if (marker != null) {
            for (int length = Math.min(pending.length(), MARKER_START.length() - 1); length > 0; length--) {
                if (pending.indexOf(MARKER_START.substring(0, length), pending.length() - length) >= 0) {
                    return length;
                }
            }
        }
        return pending.charAt(pending.length() - 1) == '\r' ? 1 : 0;
    }

    private void emit(int length) {
        if (length <= 0) {
            return;
        }
        String chunk = pending.substring(0, length).replace("\r\n", "\n");
        pending.delete(0, length);
        text.accept(chunk);
    }
}
