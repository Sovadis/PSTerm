package ua.kpi.trpz.psterm.server.net;

import java.util.List;
import ua.kpi.trpz.psterm.protocol.dto.OutputChunk;
import ua.kpi.trpz.psterm.server.session.TerminalSession;

/** Стан одного клієнтського з'єднання, доступний обробникам запитів. */
public interface ConnectionContext {

    boolean authenticated();

    void authenticate();

    /** Підписує з'єднання на події сесії; повертає буфер виводу для відтворення. */
    List<OutputChunk> attach(TerminalSession session);

    /** Виконує дію після того, як відповідь на поточний запит надіслано. */
    void afterReply(Runnable action);

    void close();
}
