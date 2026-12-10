package ua.kpi.trpz.psterm.server.net.handlers;

import ua.kpi.trpz.psterm.protocol.Message;
import ua.kpi.trpz.psterm.protocol.dto.Requests;
import ua.kpi.trpz.psterm.protocol.dto.Responses;
import ua.kpi.trpz.psterm.server.net.ConnectionContext;
import ua.kpi.trpz.psterm.server.net.RequestHandler;
import ua.kpi.trpz.psterm.server.session.SessionManager;
import ua.kpi.trpz.psterm.server.session.TerminalSession;

/** {@code session.attach}: підписує з'єднання на сесію і повертає буфер виводу. */
public final class SessionAttachHandler implements RequestHandler {

    private final SessionManager sessions;

    public SessionAttachHandler(SessionManager sessions) {
        this.sessions = sessions;
    }

    @Override
    public Object handle(ConnectionContext context, Message request) {
        TerminalSession session = Args.session(sessions, request.payloadAs(Requests.SessionRef.class).sessionId());
        return new Responses.Attach(session.cwd().toString(), session.running(), context.attach(session));
    }
}
