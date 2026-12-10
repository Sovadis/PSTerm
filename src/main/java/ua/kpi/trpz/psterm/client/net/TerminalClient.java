package ua.kpi.trpz.psterm.client.net;

import java.io.IOException;
import java.net.InetSocketAddress;
import java.net.Socket;
import java.time.Duration;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicLong;
import java.util.function.Consumer;
import ua.kpi.trpz.psterm.protocol.JsonCodec;
import ua.kpi.trpz.psterm.protocol.Message;
import ua.kpi.trpz.psterm.protocol.MessageKind;
import ua.kpi.trpz.psterm.protocol.MessageTypes;
import ua.kpi.trpz.psterm.protocol.ProtocolException;
import ua.kpi.trpz.psterm.protocol.dto.Events;
import ua.kpi.trpz.psterm.protocol.dto.HistoryEntry;
import ua.kpi.trpz.psterm.protocol.dto.ProfileDto;
import ua.kpi.trpz.psterm.protocol.dto.Requests;
import ua.kpi.trpz.psterm.protocol.dto.Responses;
import ua.kpi.trpz.psterm.protocol.dto.SessionInfo;
import ua.kpi.trpz.psterm.protocol.dto.WorkspaceDto;
import ua.kpi.trpz.psterm.transport.TcpTransport;
import ua.kpi.trpz.psterm.transport.Transport;

/**
 * Клієнт сервера терміналу: типізовані запити поверх {@link Transport} (міст) і підписка на події.
 *
 * <p>Кожен запит повертає {@link CompletableFuture}; відмова сервера завершує його {@link ProtocolException}
 * з кодом помилки, втрата зв'язку — {@link IOException}. Відповіді й події обробляються на одному потоці читання
 * в порядку надходження, тож обробники не повинні блокуватися (оновлення UI — через {@code invokeLater}).
 */
public final class TerminalClient implements AutoCloseable {

    private static final System.Logger LOG = System.getLogger(TerminalClient.class.getName());
    private static final long REQUEST_TIMEOUT_SECONDS = 30;
    private static final int MAX_RESPONSE_LENGTH = 64 << 20;

    private final Transport transport;
    private final AtomicLong nextId = new AtomicLong();
    private final Map<Long, CompletableFuture<Message>> pending = new ConcurrentHashMap<>();
    private final List<Consumer<ClientEvent>> listeners = new CopyOnWriteArrayList<>();
    private volatile ConnectionState state = ConnectionState.CONNECTED;
    private volatile boolean closedByUser;

    /** Починає читання з переданого каналу; далі слід виконати {@link #hello}. */
    public TerminalClient(Transport transport) {
        this.transport = transport;
        transport.setReceiver(this::onLine);
        transport.setCloseListener(this::onClosed);
        transport.start();
    }

    /** Підключається до сервера за TCP. */
    public static TerminalClient connect(String host, int port) throws IOException {
        Socket socket = new Socket();
        socket.connect(new InetSocketAddress(host, port), 5000);
        return new TerminalClient(new TcpTransport(socket, MAX_RESPONSE_LENGTH));
    }

    public ConnectionState state() {
        return state;
    }

    /** Підписує слухача на події; слухач викликається на потоці читання, не в EDT. */
    public void addEventListener(Consumer<ClientEvent> listener) {
        listeners.add(listener);
    }

    public void removeEventListener(Consumer<ClientEvent> listener) {
        listeners.remove(listener);
    }

    /** Автентифікація: має бути першим запитом; невірний токен завершується {@code UNAUTHENTICATED}. */
    public CompletableFuture<Responses.Hello> hello(String token, String clientName) {
        return request(MessageTypes.HELLO, new Requests.Hello(token, clientName, MessageTypes.PROTOCOL_VERSION),
                Responses.Hello.class).thenApply(hello -> {
                    state = ConnectionState.AUTHENTICATED;
                    return hello;
                });
    }

    /** Створює сесію (профіль і каталог необов'язкові) і підписує цього клієнта на її події. */
    public CompletableFuture<Responses.CreateSession> createSession(Long profileId, String cwd) {
        return request(MessageTypes.SESSION_CREATE, new Requests.CreateSession(profileId, cwd),
                Responses.CreateSession.class);
    }

    /** Підписується на події живої сесії; у відповіді — буфер виводу для відтворення. */
    public CompletableFuture<Responses.Attach> attach(String sessionId) {
        return request(MessageTypes.SESSION_ATTACH, new Requests.SessionRef(sessionId), Responses.Attach.class);
    }

    public CompletableFuture<List<SessionInfo>> listSessions() {
        return request(MessageTypes.SESSION_LIST, null, Responses.SessionList.class)
                .thenApply(Responses.SessionList::sessions);
    }

    /** Ставить команду на виконання; вивід надходить подіями, завершення — {@code CommandFinishedEvent}. */
    public CompletableFuture<Responses.Execute> execute(String sessionId, String line) {
        return request(MessageTypes.SESSION_EXECUTE, new Requests.Execute(sessionId, line), Responses.Execute.class);
    }

    /** Скасовує команду сесії (Ctrl+C). */
    public CompletableFuture<Void> cancel(String sessionId) {
        return requestVoid(MessageTypes.SESSION_CANCEL, new Requests.SessionRef(sessionId));
    }

    public CompletableFuture<Void> closeSession(String sessionId) {
        return requestVoid(MessageTypes.SESSION_CLOSE, new Requests.SessionRef(sessionId));
    }

    /** Останні {@code limit} команд сесії від найстарішої до найновішої. */
    public CompletableFuture<List<HistoryEntry>> history(String sessionId, int limit) {
        return request(MessageTypes.SESSION_HISTORY, new Requests.History(sessionId, limit), Responses.History.class)
                .thenApply(Responses.History::entries);
    }

    public CompletableFuture<List<ProfileDto>> listProfiles() {
        return request(MessageTypes.PROFILE_LIST, null, Responses.ProfileList.class)
                .thenApply(Responses.ProfileList::profiles);
    }

    /** Профіль за id; {@code null} — профіль за замовчуванням. */
    public CompletableFuture<ProfileDto> getProfile(Long id) {
        return request(MessageTypes.PROFILE_GET, new Requests.ProfileGet(id), ProfileDto.class);
    }

    /** Зберігає профіль (без id — створює); некоректні значення дають {@code INVALID_ARGUMENT}. */
    public CompletableFuture<ProfileDto> saveProfile(ProfileDto profile) {
        return request(MessageTypes.PROFILE_SAVE, new Requests.ProfileSave(profile), ProfileDto.class);
    }

    /** Збережена розкладка (JSON) або порожній результат, якщо її ще немає. */
    public CompletableFuture<Optional<String>> loadWorkspace(String name) {
        return request(MessageTypes.WORKSPACE_LOAD, new Requests.WorkspaceLoad(name), WorkspaceDto.class)
                .thenApply(workspace -> Optional.ofNullable(workspace.layoutJson()));
    }

    public CompletableFuture<Void> saveWorkspace(String name, String layoutJson) {
        return requestVoid(MessageTypes.WORKSPACE_SAVE, new WorkspaceDto(name, layoutJson));
    }

    /** Перевіряє зв'язок; результат — час обміну із сервером. */
    public CompletableFuture<Duration> ping() {
        long start = System.nanoTime();
        return request(MessageTypes.SERVER_PING, null, Responses.Ping.class)
                .thenApply(ping -> Duration.ofNanos(System.nanoTime() - start));
    }

    /** Просить сервер завершитися (після відповіді він закриває всі сесії). */
    public CompletableFuture<Void> shutdownServer() {
        return requestVoid(MessageTypes.SERVER_SHUTDOWN, null);
    }

    /** Закриває з'єднання; сервер і його сесії продовжують працювати. */
    @Override
    public void close() {
        closedByUser = true;
        transport.close();
    }

    private <T> CompletableFuture<T> request(String type, Object payload, Class<T> responseType) {
        return send(type, payload).thenApply(response -> response.payloadAs(responseType));
    }

    private CompletableFuture<Void> requestVoid(String type, Object payload) {
        return send(type, payload).thenApply(response -> null);
    }

    private CompletableFuture<Message> send(String type, Object payload) {
        long id = nextId.incrementAndGet();
        CompletableFuture<Message> reply = new CompletableFuture<>();
        pending.put(id, reply);
        reply.orTimeout(REQUEST_TIMEOUT_SECONDS, TimeUnit.SECONDS).whenComplete((message, error) -> pending.remove(id));
        try {
            transport.send(JsonCodec.encode(Message.request(id, type, payload)));
        } catch (IOException e) {
            reply.completeExceptionally(e);
        }
        return reply;
    }

    private void onLine(String line) {
        Message message;
        try {
            message = JsonCodec.decode(line);
        } catch (ProtocolException e) {
            return;
        }
        if (message.kind() == MessageKind.RESPONSE && message.id() != null) {
            CompletableFuture<Message> reply = pending.remove(message.id());
            if (reply != null) {
                complete(reply, message);
            }
        } else if (message.kind() == MessageKind.EVENT) {
            dispatch(message);
        }
    }

    private static void complete(CompletableFuture<Message> reply, Message response) {
        if (response.ok()) {
            reply.complete(response);
        } else {
            reply.completeExceptionally(new ProtocolException(response.error().code(), response.error().message()));
        }
    }

    private void dispatch(Message event) {
        ClientEvent clientEvent = switch (event.type()) {
            case MessageTypes.EVENT_OUTPUT -> {
                Events.Output e = event.payloadAs(Events.Output.class);
                yield new ClientEvent.OutputEvent(e.sessionId(), e.seq(), e.stream(), e.text());
            }
            case MessageTypes.EVENT_COMMAND_FINISHED -> {
                Events.CommandFinished e = event.payloadAs(Events.CommandFinished.class);
                yield new ClientEvent.CommandFinishedEvent(e.sessionId(), e.commandId(), e.exitCode(), e.cwd(),
                        e.durationMs());
            }
            case MessageTypes.EVENT_SESSION_CLOSED -> {
                Events.SessionClosed e = event.payloadAs(Events.SessionClosed.class);
                yield new ClientEvent.SessionClosedEvent(e.sessionId(), e.reason());
            }
            case MessageTypes.EVENT_HOST_RESTARTED -> {
                Events.HostRestarted e = event.payloadAs(Events.HostRestarted.class);
                yield new ClientEvent.HostRestartedEvent(e.sessionId(), e.cwd(), e.reason());
            }
            default -> null;
        };
        if (clientEvent != null) {
            publish(clientEvent);
        }
    }

    private void publish(ClientEvent event) {
        for (Consumer<ClientEvent> listener : listeners) {
            try {
                listener.accept(event);
            } catch (RuntimeException e) {
                LOG.log(System.Logger.Level.ERROR, "Помилка в обробнику події", e);
            }
        }
    }

    private void onClosed() {
        state = ConnectionState.DISCONNECTED;
        IOException lost = new IOException("З'єднання із сервером закрито");
        pending.values().forEach(reply -> reply.completeExceptionally(lost));
        if (!closedByUser) {
            publish(new ClientEvent.ConnectionLostEvent("З'єднання із сервером втрачено"));
        }
    }
}
