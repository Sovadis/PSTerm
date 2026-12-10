package ua.kpi.trpz.psterm.server.net;

import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Consumer;
import ua.kpi.trpz.psterm.protocol.JsonCodec;
import ua.kpi.trpz.psterm.protocol.Message;
import ua.kpi.trpz.psterm.protocol.MessageTypes;
import ua.kpi.trpz.psterm.protocol.dto.Events;
import ua.kpi.trpz.psterm.protocol.dto.OutputChunk;
import ua.kpi.trpz.psterm.server.session.SessionListener;
import ua.kpi.trpz.psterm.server.session.TerminalSession;
import ua.kpi.trpz.psterm.transport.Transport;

/** Одне підключення клієнта: читає запити, відповідає і пересилає події підписаних сесій. */
final class ClientConnection implements ConnectionContext, SessionListener {

    private static final System.Logger LOG = System.getLogger(ClientConnection.class.getName());

    private final Transport transport;
    private final RequestRouter router;
    private final Consumer<ClientConnection> onClosed;
    private final Set<TerminalSession> attached = ConcurrentHashMap.newKeySet();
    private final List<Runnable> afterReply = new ArrayList<>();
    private volatile boolean authenticated;

    ClientConnection(Transport transport, RequestRouter router, Consumer<ClientConnection> onClosed) {
        this.transport = transport;
        this.router = router;
        this.onClosed = onClosed;
    }

    void start() {
        transport.setReceiver(this::onLine);
        transport.setCloseListener(this::onTransportClosed);
        transport.start();
    }

    @Override
    public boolean authenticated() {
        return authenticated;
    }

    @Override
    public void authenticate() {
        authenticated = true;
    }

    @Override
    public List<OutputChunk> attach(TerminalSession session) {
        attached.add(session);
        return session.attach(this);
    }

    @Override
    public void afterReply(Runnable action) {
        afterReply.add(action);
    }

    @Override
    public void close() {
        transport.close();
    }

    @Override
    public void onOutput(String sessionId, OutputChunk chunk) {
        send(Message.event(MessageTypes.EVENT_OUTPUT,
                new Events.Output(sessionId, chunk.seq(), chunk.stream(), chunk.text())));
    }

    @Override
    public void onCommandFinished(String sessionId, long commandId, int exitCode, String cwd, long durationMs) {
        send(Message.event(MessageTypes.EVENT_COMMAND_FINISHED,
                new Events.CommandFinished(sessionId, commandId, exitCode, cwd, durationMs)));
    }

    @Override
    public void onHostRestarted(String sessionId, String cwd, String reason) {
        send(Message.event(MessageTypes.EVENT_HOST_RESTARTED, new Events.HostRestarted(sessionId, cwd, reason)));
    }

    @Override
    public void onSessionClosed(String sessionId, String reason) {
        send(Message.event(MessageTypes.EVENT_SESSION_CLOSED, new Events.SessionClosed(sessionId, reason)));
    }

    private void onLine(String line) {
        send(router.route(this, line));
        List<Runnable> actions = new ArrayList<>(afterReply);
        afterReply.clear();
        actions.forEach(Runnable::run);
    }

    private void send(Message message) {
        try {
            transport.send(JsonCodec.encode(message));
        } catch (IOException e) {
            LOG.log(System.Logger.Level.DEBUG, "Не вдалося надіслати повідомлення клієнту", e);
            transport.close();
        }
    }

    private void onTransportClosed() {
        attached.forEach(session -> session.detach(this));
        attached.clear();
        onClosed.accept(this);
    }
}
