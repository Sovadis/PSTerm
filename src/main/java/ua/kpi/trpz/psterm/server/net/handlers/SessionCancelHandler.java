package ua.kpi.trpz.psterm.server.net.handlers;

import ua.kpi.trpz.psterm.protocol.Message;
import ua.kpi.trpz.psterm.protocol.dto.Requests;
import ua.kpi.trpz.psterm.server.net.ConnectionContext;
import ua.kpi.trpz.psterm.server.net.RequestHandler;
import ua.kpi.trpz.psterm.server.session.SessionManager;

/** {@code session.cancel}: скасовує команду, що виконується. */
public final class SessionCancelHandler implements RequestHandler {

    private final SessionManager sessions;

    public SessionCancelHandler(SessionManager sessions) {
        this.sessions = sessions;
    }

    @Override
    public Object handle(ConnectionContext context, Message request) {
        Args.session(sessions, request.payloadAs(Requests.SessionRef.class).sessionId()).cancel();
        return null;
    }
}
