package ua.kpi.trpz.psterm.server.net.handlers;

import java.io.IOException;
import ua.kpi.trpz.psterm.protocol.Message;
import ua.kpi.trpz.psterm.protocol.dto.Requests;
import ua.kpi.trpz.psterm.protocol.dto.Responses;
import ua.kpi.trpz.psterm.server.net.ConnectionContext;
import ua.kpi.trpz.psterm.server.net.RequestHandler;
import ua.kpi.trpz.psterm.server.session.SessionManager;
import ua.kpi.trpz.psterm.server.session.TerminalSession;

/** {@code session.create}: створює сесію і одразу підписує на неї автора запиту. */
public final class SessionCreateHandler implements RequestHandler {

    private final SessionManager sessions;

    public SessionCreateHandler(SessionManager sessions) {
        this.sessions = sessions;
    }

    @Override
    public Object handle(ConnectionContext context, Message request) throws IOException {
        Requests.CreateSession create = request.payloadAs(Requests.CreateSession.class);
        TerminalSession session = sessions.create(create.profileId(), create.cwd());
        context.attach(session);
        return new Responses.CreateSession(session.id(), session.cwd().toString(), session.info().title());
    }
}
