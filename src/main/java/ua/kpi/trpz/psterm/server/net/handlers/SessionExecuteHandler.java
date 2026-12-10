package ua.kpi.trpz.psterm.server.net.handlers;

import ua.kpi.trpz.psterm.protocol.Message;
import ua.kpi.trpz.psterm.protocol.ProtocolException;
import ua.kpi.trpz.psterm.protocol.dto.Requests;
import ua.kpi.trpz.psterm.server.net.ConnectionContext;
import ua.kpi.trpz.psterm.server.net.RequestHandler;
import ua.kpi.trpz.psterm.server.session.SessionManager;

/** {@code session.execute}: ставить команду на виконання; вивід надходить подіями. */
public final class SessionExecuteHandler implements RequestHandler {

    private final SessionManager sessions;

    public SessionExecuteHandler(SessionManager sessions) {
        this.sessions = sessions;
    }

    @Override
    public Object handle(ConnectionContext context, Message request) {
        Requests.Execute execute = request.payloadAs(Requests.Execute.class);
        if (execute.line() == null) {
            throw ProtocolException.invalidArgument("Поле line обов'язкове");
        }
        return Args.session(sessions, execute.sessionId()).execute(execute.line());
    }
}
