package ua.kpi.trpz.psterm.server.net.handlers;

import java.nio.file.Path;
import ua.kpi.trpz.psterm.protocol.ErrorCode;
import ua.kpi.trpz.psterm.protocol.Message;
import ua.kpi.trpz.psterm.protocol.MessageTypes;
import ua.kpi.trpz.psterm.protocol.ProtocolException;
import ua.kpi.trpz.psterm.protocol.dto.Requests;
import ua.kpi.trpz.psterm.protocol.dto.Responses;
import ua.kpi.trpz.psterm.server.net.AuthGuard;
import ua.kpi.trpz.psterm.server.net.ConnectionContext;
import ua.kpi.trpz.psterm.server.net.RequestHandler;
import ua.kpi.trpz.psterm.server.session.SessionManager;

/** {@code hello}: перевіряє токен і версію протоколу, відкриває доступ до решти запитів. */
public final class HelloHandler implements RequestHandler {

    private final AuthGuard auth;
    private final SessionManager sessions;
    private final String serverVersion;
    private final Path dataDir;

    public HelloHandler(AuthGuard auth, SessionManager sessions, String serverVersion, Path dataDir) {
        this.auth = auth;
        this.sessions = sessions;
        this.serverVersion = serverVersion;
        this.dataDir = dataDir;
    }

    @Override
    public Object handle(ConnectionContext context, Message request) {
        Requests.Hello hello = request.payloadAs(Requests.Hello.class);
        if (!auth.accepts(hello.token())) {
            throw new ProtocolException(ErrorCode.UNAUTHENTICATED, "Невірний токен");
        }
        if (hello.protocol() != MessageTypes.PROTOCOL_VERSION) {
            throw ProtocolException.invalidArgument("Непідтримувана версія протоколу: " + hello.protocol());
        }
        context.authenticate();
        return new Responses.Hello(serverVersion, sessions.defaultShell(), dataDir.toString());
    }
}
