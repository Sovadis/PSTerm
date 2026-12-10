package ua.kpi.trpz.psterm.server.net.handlers;

import java.util.NoSuchElementException;
import ua.kpi.trpz.psterm.protocol.Message;
import ua.kpi.trpz.psterm.protocol.dto.Requests;
import ua.kpi.trpz.psterm.server.net.ConnectionContext;
import ua.kpi.trpz.psterm.server.net.RequestHandler;
import ua.kpi.trpz.psterm.server.session.SessionManager;

/** {@code session.close}: закриває сесію разом з її PowerShell-хостом. */
public final class SessionCloseHandler implements RequestHandler {

    private final SessionManager sessions;

    public SessionCloseHandler(SessionManager sessions) {
        this.sessions = sessions;
    }

    @Override
    public Object handle(ConnectionContext context, Message request) {
        String sessionId = Args.requireText(request.payloadAs(Requests.SessionRef.class).sessionId(), "sessionId");
        if (!sessions.close(sessionId, "closed-by-client")) {
            throw new NoSuchElementException("Сесію не знайдено: " + sessionId);
        }
        return null;
    }
}
