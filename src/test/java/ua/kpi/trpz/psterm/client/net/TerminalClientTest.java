package ua.kpi.trpz.psterm.client.net;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.BlockingQueue;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.TimeUnit;
import java.util.function.Function;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import ua.kpi.trpz.psterm.protocol.ErrorCode;
import ua.kpi.trpz.psterm.protocol.JsonCodec;
import ua.kpi.trpz.psterm.protocol.Message;
import ua.kpi.trpz.psterm.protocol.MessageKind;
import ua.kpi.trpz.psterm.protocol.MessageTypes;
import ua.kpi.trpz.psterm.protocol.ProtocolException;
import ua.kpi.trpz.psterm.protocol.dto.CommandKind;
import ua.kpi.trpz.psterm.protocol.dto.Events;
import ua.kpi.trpz.psterm.protocol.dto.HistoryEntry;
import ua.kpi.trpz.psterm.protocol.dto.OutputChunk;
import ua.kpi.trpz.psterm.protocol.dto.ProfileDto;
import ua.kpi.trpz.psterm.protocol.dto.Requests;
import ua.kpi.trpz.psterm.protocol.dto.Responses;
import ua.kpi.trpz.psterm.protocol.dto.SessionInfo;
import ua.kpi.trpz.psterm.protocol.dto.ShellInfo;
import ua.kpi.trpz.psterm.protocol.dto.StreamKind;
import ua.kpi.trpz.psterm.protocol.dto.WorkspaceDto;
import ua.kpi.trpz.psterm.transport.PipeTransport;
import ua.kpi.trpz.psterm.transport.Transport;

/** Перевіряє клієнта на підставному сервері: типізовані запити, кореляцію відповідей, події, втрату зв'язку. */
class TerminalClientTest {

    private PipeTransport.Pair pair;
    private Transport serverSide;
    private TerminalClient client;
    private final BlockingQueue<Message> requests = new LinkedBlockingQueue<>();
    private volatile Function<Message, Message> script = request -> Message.response(request, null);

    @BeforeEach
    void connect() {
        pair = PipeTransport.pair();
        serverSide = pair.second();
        serverSide.setReceiver(line -> {
            Message request = JsonCodec.decode(line);
            requests.add(request);
            Message reply = script.apply(request);
            if (reply != null) {
                push(reply);
            }
        });
        serverSide.start();
        client = new TerminalClient(pair.first());
    }

    @AfterEach
    void close() {
        client.close();
        serverSide.close();
    }

    private void push(Message message) {
        try {
            serverSide.send(JsonCodec.encode(message));
        } catch (IOException e) {
            throw new AssertionError(e);
        }
    }

    private Message lastRequest() throws InterruptedException {
        return requests.poll(5, TimeUnit.SECONDS);
    }

    private static <T> T get(CompletableFuture<T> future) throws Exception {
        return future.get(10, TimeUnit.SECONDS);
    }

    @Test
    void helloSendsTokenAndAuthenticatesTheClient() throws Exception {
        script = request -> Message.response(request,
                new Responses.Hello("1.0", new ShellInfo("C:\\ps.exe", "5.1"), "C:\\data"));
        assertEquals(ConnectionState.CONNECTED, client.state());

        Responses.Hello hello = get(client.hello("tok", "ui"));

        Message sent = lastRequest();
        assertEquals(MessageKind.REQUEST, sent.kind());
        assertEquals(MessageTypes.HELLO, sent.type());
        assertEquals(new Requests.Hello("tok", "ui", MessageTypes.PROTOCOL_VERSION), sent.payloadAs(Requests.Hello.class));
        assertEquals("5.1", hello.shell().version());
        assertEquals(ConnectionState.AUTHENTICATED, client.state());
    }

    @Test
    void failedResponseCompletesTheFutureWithTheServerErrorCode() {
        script = request -> Message.failure(request.id(), request.type(), ErrorCode.UNAUTHENTICATED, "Невірний токен");

        ExecutionException e = assertThrows(ExecutionException.class, () -> get(client.hello("bad", "ui")));

        ProtocolException cause = assertInstanceOf(ProtocolException.class, e.getCause());
        assertEquals(ErrorCode.UNAUTHENTICATED, cause.code());
        assertEquals("Невірний токен", cause.getMessage());
        assertEquals(ConnectionState.CONNECTED, client.state());
    }

    @Test
    void createSessionSendsProfileAndDirectory() throws Exception {
        script = request -> Message.response(request, new Responses.CreateSession("s1", "C:\\work", "PowerShell 1"));

        Responses.CreateSession created = get(client.createSession(5L, "C:\\work"));

        assertEquals(MessageTypes.SESSION_CREATE, lastRequest().type());
        assertEquals("s1", created.sessionId());
        assertEquals("PowerShell 1", created.title());
        script = request -> {
            assertEquals(new Requests.CreateSession(null, null), request.payloadAs(Requests.CreateSession.class));
            return Message.response(request, created);
        };
        get(client.createSession(null, null));
    }

    @Test
    void attachReturnsReplay() throws Exception {
        script = request -> Message.response(request, new Responses.Attach("C:\\x", true,
                List.of(new OutputChunk(1, StreamKind.STDOUT, "a"), new OutputChunk(2, StreamKind.INFO, "b"))));

        Responses.Attach attach = get(client.attach("s1"));

        Message sent = lastRequest();
        assertEquals(MessageTypes.SESSION_ATTACH, sent.type());
        assertEquals("s1", sent.payloadAs(Requests.SessionRef.class).sessionId());
        assertTrue(attach.running());
        assertEquals(2, attach.replay().size());
        assertEquals(StreamKind.INFO, attach.replay().get(1).stream());
    }

    @Test
    void listSessionsUnwrapsTheList() throws Exception {
        SessionInfo info = new SessionInfo("s1", "PowerShell 1", "C:\\", false, "2026-01-01T00:00:00Z");
        script = request -> Message.response(request, new Responses.SessionList(List.of(info)));

        assertEquals(List.of(info), get(client.listSessions()));
        assertEquals(MessageTypes.SESSION_LIST, lastRequest().type());
    }

    @Test
    void executeReturnsCommandIdAndKind() throws Exception {
        script = request -> Message.response(request, new Responses.Execute(7, CommandKind.EXECUTABLE));

        Responses.Execute execute = get(client.execute("s1", "cmd.exe /c dir"));

        assertEquals(new Requests.Execute("s1", "cmd.exe /c dir"), lastRequest().payloadAs(Requests.Execute.class));
        assertEquals(7, execute.commandId());
        assertEquals(CommandKind.EXECUTABLE, execute.kind());
    }

    @Test
    void cancelAndCloseSessionSendTheSessionId() throws Exception {
        get(client.cancel("s1"));
        Message cancel = lastRequest();
        get(client.closeSession("s2"));
        Message close = lastRequest();

        assertEquals(MessageTypes.SESSION_CANCEL, cancel.type());
        assertEquals("s1", cancel.payloadAs(Requests.SessionRef.class).sessionId());
        assertEquals(MessageTypes.SESSION_CLOSE, close.type());
        assertEquals("s2", close.payloadAs(Requests.SessionRef.class).sessionId());
    }

    @Test
    void historyUnwrapsEntries() throws Exception {
        HistoryEntry entry = new HistoryEntry("dir", 0, "2026-01-01T00:00:00Z", 5);
        script = request -> Message.response(request, new Responses.History(List.of(entry)));

        assertEquals(List.of(entry), get(client.history("s1", 50)));
        assertEquals(new Requests.History("s1", 50), lastRequest().payloadAs(Requests.History.class));
    }

    private static ProfileDto profile(Long id) {
        return new ProfileDto(id, "Default", "light", "Consolas", 14, 0xFFFFFF, 1100, 700, null, null, true,
                Map.of("COMMAND", 0x0000CC));
    }

    @Test
    void profileCallsRoundTripTheDto() throws Exception {
        script = request -> switch (request.type()) {
            case MessageTypes.PROFILE_LIST -> Message.response(request, new Responses.ProfileList(List.of(profile(1L))));
            case MessageTypes.PROFILE_GET -> Message.response(request, profile(1L));
            default -> Message.response(request, request.payloadAs(Requests.ProfileSave.class).profile());
        };

        assertEquals(List.of(profile(1L)), get(client.listProfiles()));
        lastRequest();
        assertEquals(profile(1L), get(client.getProfile(null)));
        assertNull(lastRequest().payloadAs(Requests.ProfileGet.class).id());
        assertEquals(profile(1L), get(client.saveProfile(profile(1L))));
        assertEquals(profile(1L), lastRequest().payloadAs(Requests.ProfileSave.class).profile());
    }

    @Test
    void workspaceLoadGivesOptionalAndSaveSendsTheLayout() throws Exception {
        script = request -> request.type().equals(MessageTypes.WORKSPACE_LOAD)
                ? Message.response(request, new WorkspaceDto("main", request.payloadAs(Requests.WorkspaceLoad.class)
                        .name().equals("main") ? "{\"a\":1}" : null))
                : Message.response(request, null);

        assertEquals(Optional.of("{\"a\":1}"), get(client.loadWorkspace("main")));
        assertEquals(Optional.empty(), get(client.loadWorkspace("other")));
        requests.clear();
        get(client.saveWorkspace("main", "{\"b\":2}"));

        assertEquals(new WorkspaceDto("main", "{\"b\":2}"), lastRequest().payloadAs(WorkspaceDto.class));
    }

    @Test
    void pingAndShutdownUseTheirTypes() throws Exception {
        script = request -> Message.response(request, new Responses.Ping(123));

        assertTrue(get(client.ping()).toMillis() < 5000);
        assertEquals(MessageTypes.SERVER_PING, lastRequest().type());
        get(client.shutdownServer());
        assertEquals(MessageTypes.SERVER_SHUTDOWN, lastRequest().type());
    }

    @Test
    void responsesAreMatchedToRequestsByIdEvenWhenReorderedOnTheWire() throws Exception {
        List<Message> held = new ArrayList<>();
        script = request -> {
            synchronized (held) {
                held.add(request);
                if (held.size() < 2) {
                    return null;
                }
                push(Message.response(held.get(1), new Responses.Execute(2, CommandKind.POWERSHELL)));
                return Message.response(held.get(0), new Responses.Execute(1, CommandKind.POWERSHELL));
            }
        };

        CompletableFuture<Responses.Execute> first = client.execute("s", "one");
        CompletableFuture<Responses.Execute> second = client.execute("s", "two");

        assertEquals(1, get(first).commandId());
        assertEquals(2, get(second).commandId());
    }

    @Test
    void eventsAreMappedToTypedClientEvents() throws Exception {
        BlockingQueue<ClientEvent> received = new LinkedBlockingQueue<>();
        client.addEventListener(received::add);

        push(Message.event(MessageTypes.EVENT_OUTPUT, new Events.Output("s1", 4, StreamKind.STDERR, "err\n")));
        push(Message.event(MessageTypes.EVENT_COMMAND_FINISHED, new Events.CommandFinished("s1", 9, 2, "C:\\x", 120)));
        push(Message.event(MessageTypes.EVENT_SESSION_CLOSED, new Events.SessionClosed("s1", "closed-by-client")));
        push(Message.event(MessageTypes.EVENT_HOST_RESTARTED, new Events.HostRestarted("s1", "C:\\y", "cancelled")));

        assertEquals(new ClientEvent.OutputEvent("s1", 4, StreamKind.STDERR, "err\n"), received.poll(5, TimeUnit.SECONDS));
        assertEquals(new ClientEvent.CommandFinishedEvent("s1", 9, 2, "C:\\x", 120), received.poll(5, TimeUnit.SECONDS));
        assertEquals(new ClientEvent.SessionClosedEvent("s1", "closed-by-client"), received.poll(5, TimeUnit.SECONDS));
        assertEquals(new ClientEvent.HostRestartedEvent("s1", "C:\\y", "cancelled"), received.poll(5, TimeUnit.SECONDS));
    }

    @Test
    void unknownEventsAndGarbageAreIgnoredAndRemovedListenersAreSilent() throws Exception {
        BlockingQueue<ClientEvent> kept = new LinkedBlockingQueue<>();
        BlockingQueue<ClientEvent> removed = new LinkedBlockingQueue<>();
        java.util.function.Consumer<ClientEvent> removedListener = removed::add;
        client.addEventListener(kept::add);
        client.addEventListener(removedListener);
        client.removeEventListener(removedListener);

        push(Message.event("somethingNew", Map.of()));
        serverSide.send("not json at all");
        push(Message.event(MessageTypes.EVENT_SESSION_CLOSED, new Events.SessionClosed("s", "r")));

        assertInstanceOf(ClientEvent.SessionClosedEvent.class, kept.poll(5, TimeUnit.SECONDS));
        assertTrue(removed.isEmpty());
    }

    @Test
    void failingListenerDoesNotStopOthers() throws Exception {
        BlockingQueue<ClientEvent> received = new LinkedBlockingQueue<>();
        client.addEventListener(event -> {
            throw new IllegalStateException("слухач зламався");
        });
        client.addEventListener(received::add);

        push(Message.event(MessageTypes.EVENT_SESSION_CLOSED, new Events.SessionClosed("s", "r")));
        push(Message.event(MessageTypes.EVENT_SESSION_CLOSED, new Events.SessionClosed("t", "r")));

        assertEquals("s", ((ClientEvent.SessionClosedEvent) received.poll(5, TimeUnit.SECONDS)).sessionId());
        assertEquals("t", ((ClientEvent.SessionClosedEvent) received.poll(5, TimeUnit.SECONDS)).sessionId());
    }

    @Test
    void lostConnectionFailsPendingRequestsAndPublishesAnEvent() throws Exception {
        script = request -> null;
        BlockingQueue<ClientEvent> received = new LinkedBlockingQueue<>();
        client.addEventListener(received::add);
        CompletableFuture<Responses.Execute> pending = client.execute("s", "Start-Sleep 30");
        lastRequest();

        serverSide.close();

        ExecutionException e = assertThrows(ExecutionException.class, () -> get(pending));
        assertInstanceOf(IOException.class, e.getCause());
        assertInstanceOf(ClientEvent.ConnectionLostEvent.class, received.poll(5, TimeUnit.SECONDS));
        assertEquals(ConnectionState.DISCONNECTED, client.state());
    }

    @Test
    void requestAfterConnectionLossFailsWithIoException() throws Exception {
        serverSide.close();
        for (int i = 0; i < 50 && client.state() != ConnectionState.DISCONNECTED; i++) {
            Thread.sleep(50);
        }

        ExecutionException e = assertThrows(ExecutionException.class, () -> get(client.ping()));

        assertInstanceOf(IOException.class, e.getCause());
    }

    @Test
    void closingTheClientDoesNotPublishConnectionLost() throws Exception {
        BlockingQueue<ClientEvent> received = new LinkedBlockingQueue<>();
        client.addEventListener(received::add);

        client.close();

        for (int i = 0; i < 50 && client.state() != ConnectionState.DISCONNECTED; i++) {
            Thread.sleep(50);
        }
        assertEquals(ConnectionState.DISCONNECTED, client.state());
        assertFalse(received.poll(300, TimeUnit.MILLISECONDS) != null);
    }
}
