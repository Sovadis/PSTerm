package ua.kpi.trpz.psterm.server.net.handlers;

import ua.kpi.trpz.psterm.protocol.Message;
import ua.kpi.trpz.psterm.protocol.dto.Responses;
import ua.kpi.trpz.psterm.server.net.ConnectionContext;
import ua.kpi.trpz.psterm.server.net.RequestHandler;

/** {@code server.ping}: повертає час сервера (мс від епохи). */
public final class PingHandler implements RequestHandler {

    @Override
    public Object handle(ConnectionContext context, Message request) {
        return new Responses.Ping(System.currentTimeMillis());
    }
}
