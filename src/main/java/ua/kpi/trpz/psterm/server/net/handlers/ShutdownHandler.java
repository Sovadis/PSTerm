package ua.kpi.trpz.psterm.server.net.handlers;

import ua.kpi.trpz.psterm.protocol.Message;
import ua.kpi.trpz.psterm.server.net.ConnectionContext;
import ua.kpi.trpz.psterm.server.net.RequestHandler;

/** {@code server.shutdown}: завершує сервер після надсилання відповіді. */
public final class ShutdownHandler implements RequestHandler {

    private final Runnable stopServer;

    public ShutdownHandler(Runnable stopServer) {
        this.stopServer = stopServer;
    }

    @Override
    public Object handle(ConnectionContext context, Message request) {
        context.afterReply(stopServer);
        return null;
    }
}
