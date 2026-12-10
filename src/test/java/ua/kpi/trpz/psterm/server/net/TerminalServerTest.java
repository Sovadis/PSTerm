package ua.kpi.trpz.psterm.server.net;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import ua.kpi.trpz.psterm.client.net.ClientEvent;
import ua.kpi.trpz.psterm.client.net.TerminalClient;
import ua.kpi.trpz.psterm.protocol.ErrorCode;
import ua.kpi.trpz.psterm.protocol.JsonCodec;
import ua.kpi.trpz.psterm.protocol.Message;
import ua.kpi.trpz.psterm.protocol.MessageTypes;
import ua.kpi.trpz.psterm.protocol.ProtocolException;
import ua.kpi.trpz.psterm.protocol.dto.CommandKind;
import ua.kpi.trpz.psterm.protocol.dto.HistoryEntry;
import ua.kpi.trpz.psterm.protocol.dto.ProfileDto;
import ua.kpi.trpz.psterm.protocol.dto.Requests;
import ua.kpi.trpz.psterm.protocol.dto.Responses;
import ua.kpi.trpz.psterm.protocol.dto.StreamKind;
import ua.kpi.trpz.psterm.server.app.ServerConfig;
import ua.kpi.trpz.psterm.server.app.ServerInfoFile;
import ua.kpi.trpz.psterm.testsupport.EventCollector;
import ua.kpi.trpz.psterm.testsupport.RawClient;
import ua.kpi.trpz.psterm.testsupport.TestShell;

/** Сценарії клієнт-сервер через TCP на localhost. */
class TerminalServerTest {

    private static final String TOKEN = "test-token";

    @TempDir
    Path dir;

    private TerminalServer server;
    private final List<AutoCloseable> toClose = new ArrayList<>();

    @BeforeEach
    void startServer() throws IOException {
        dir = dir.toRealPath();
        server = new TerminalServer(new ServerConfig("127.0.0.1", 0, dir, TOKEN, false));
        server.start();
    }

    @AfterEach
    void stopServer() throws Exception {
        for (AutoCloseable closeable : toClose) {
            closeable.close();
        }
        server.stop();
    }

    private TerminalClient connect() throws Exception {
        TerminalClient client = TerminalClient.connect("127.0.0.1", server.port());
        toClose.add(client);
        client.hello(TOKEN, "test").get(30, TimeUnit.SECONDS);
        return client;
    }

    private RawClient raw() throws IOException {
        RawClient client = new RawClient(server.port());
        toClose.add(client);
        return client;
    }

    private static <T> T await(java.util.concurrent.CompletableFuture<T> future) throws Exception {
        return future.get(30, TimeUnit.SECONDS);
    }

    private static ProtocolException failure(java.util.concurrent.CompletableFuture<?> future) {
        ExecutionException e = assertThrows(ExecutionException.class, () -> future.get(30, TimeUnit.SECONDS));
        return (ProtocolException) e.getCause();
    }

    @Test
    void serverListensOnLoopbackAndPublishesServerJson() {
        ServerInfoFile.Info info = ServerInfoFile.read(dir).orElseThrow();

        assertEquals("127.0.0.1", info.host());
        assertEquals(server.port(), info.port());
        assertEquals(TOKEN, info.token());
        assertEquals(ProcessHandle.current().pid(), info.pid());
    }

    @Test
    void wrongTokenIsRejectedAndTheConnectionIsClosed() throws Exception {
        RawClient client = raw();

        client.send(Message.request(1, MessageTypes.HELLO, new Requests.Hello("wrong", "t", 1)));

        Message response = client.receive();
        assertFalse(response.ok());
        assertEquals(ErrorCode.UNAUTHENTICATED, response.error().code());
        assertTrue(client.awaitClosed(5));
    }

    @Test
    void requestWithoutHelloIsRejectedAndTheConnectionIsClosed() throws Exception {
        RawClient client = raw();

        client.send(Message.request(1, MessageTypes.SESSION_LIST, null));

        assertEquals(ErrorCode.UNAUTHENTICATED, client.receive().error().code());
        assertTrue(client.awaitClosed(5));
    }

    @Test
    void malformedAndOversizedRequestsDoNotBreakTheConnection() throws Exception {
        RawClient client = raw();
        client.send(Message.request(1, MessageTypes.HELLO, new Requests.Hello(TOKEN, "t", 1)));
        assertTrue(client.receive().ok());

        client.sendLine("{garbage");
        assertEquals(ErrorCode.INVALID_ARGUMENT, client.receive().error().code());

        client.sendLine("{\"id\":5,\"kind\":\"request\",\"type\":\"no.such\"}");
        Message unknown = client.receive();
        assertEquals(ErrorCode.INVALID_ARGUMENT, unknown.error().code());
        assertEquals(5L, unknown.id());

        client.sendLine("x".repeat(JsonCodec.MAX_REQUEST_LENGTH + 10_000));
        assertEquals(ErrorCode.TOO_LARGE, client.receive().error().code());

        client.send(Message.request(2, MessageTypes.SERVER_PING, null));
        Message pong = client.receive();
        assertTrue(pong.ok());
        assertEquals(2L, pong.id());
    }

    @Test
    void helloReportsVersionShellAndDataDirectory() throws Exception {
        TerminalClient client = TerminalClient.connect("127.0.0.1", server.port());
        toClose.add(client);

        Responses.Hello hello = await(client.hello(TOKEN, "test"));

        assertEquals(TerminalServer.SERVER_VERSION, hello.serverVersion());
        assertEquals(dir.toString(), hello.dataDir());
        assertNotNull(hello.shell());
    }

    @Test
    void tooManyConnectionsAreRefused() throws Exception {
        List<RawClient> clients = new ArrayList<>();
        for (int i = 0; i < TerminalServer.MAX_CONNECTIONS; i++) {
            clients.add(raw());
        }
        Thread.sleep(300);

        RawClient extra = raw();

        assertTrue(extra.awaitClosed(5));
        assertFalse(clients.get(0).awaitClosed(0));
    }

    @Test
    void profilesCanBeListedCreatedUpdatedAndAreValidated() throws Exception {
        TerminalClient client = connect();

        ProfileDto defaults = await(client.getProfile(null));
        assertEquals("Default", defaults.name());
        assertEquals(1, await(client.listProfiles()).size());

        ProfileDto created = await(client.saveProfile(new ProfileDto(null, "Dark", "dark", "Consolas", 18, 0x1E1E1E, 1200,
                800, null, null, false, Map.of("COMMAND", 0xFFFFFF))));
        assertNotNull(created.id());
        assertEquals(created, await(client.getProfile(created.id())));

        ProfileDto updated = await(client.saveProfile(new ProfileDto(created.id(), "Dark", "dark", "Consolas", 20,
                0x000000, 1200, 800, null, null, false, Map.of("COMMAND", 0x00FF00))));
        assertEquals(20, updated.fontSize());
        assertEquals(2, await(client.listProfiles()).size());

        ProfileDto invalid = new ProfileDto(created.id(), "Dark", "dark", "Consolas", 99, 0, 1200, 800, null, null, false,
                Map.of());
        assertEquals(ErrorCode.INVALID_ARGUMENT, failure(client.saveProfile(invalid)).code());
        assertEquals(ErrorCode.NOT_FOUND, failure(client.getProfile(98765L)).code());
        assertEquals(20, await(client.getProfile(created.id())).fontSize());
    }

    @Test
    void workspaceIsSavedAndLoaded() throws Exception {
        TerminalClient client = connect();
        assertTrue(await(client.loadWorkspace("main")).isEmpty());

        await(client.saveWorkspace("main", "{\"tabs\":[{\"title\":\"Вкладка\"}],\"active\":0}"));

        assertEquals("{\"tabs\":[{\"title\":\"Вкладка\"}],\"active\":0}", await(client.loadWorkspace("main")).orElseThrow());
        assertEquals(ErrorCode.INVALID_ARGUMENT, failure(client.saveWorkspace("main", " ")).code());
    }

    @Test
    void settingsAndLayoutSurviveARestartOfTheServer() throws Exception {
        TerminalClient client = connect();
        ProfileDto profile = await(client.getProfile(null));
        await(client.saveProfile(new ProfileDto(profile.id(), profile.name(), "solarized", "Courier New", 22,
                0xFDF6E3, 1500, 900, null, null, true, profile.syntaxColors())));
        await(client.saveWorkspace("main", "{\"active\":2}"));
        client.close();
        server.stop();

        server = new TerminalServer(new ServerConfig("127.0.0.1", 0, dir, TOKEN, false));
        server.start();
        TerminalClient again = connect();

        ProfileDto restored = await(again.getProfile(null));
        assertEquals("solarized", restored.theme());
        assertEquals(22, restored.fontSize());
        assertEquals(1500, restored.windowWidth());
        assertEquals("{\"active\":2}", await(again.loadWorkspace("main")).orElseThrow());
    }

    @Test
    void unknownSessionIsNotFoundForEveryRequest() throws Exception {
        TerminalClient client = connect();

        assertEquals(ErrorCode.NOT_FOUND, failure(client.attach("nope")).code());
        assertEquals(ErrorCode.NOT_FOUND, failure(client.execute("nope", "dir")).code());
        assertEquals(ErrorCode.NOT_FOUND, failure(client.cancel("nope")).code());
        assertEquals(ErrorCode.NOT_FOUND, failure(client.closeSession("nope")).code());
        assertEquals(ErrorCode.NOT_FOUND, failure(client.history("nope", 5)).code());
        assertEquals(ErrorCode.INVALID_ARGUMENT, failure(client.attach(null)).code());
        assertEquals(ErrorCode.INVALID_ARGUMENT, failure(client.history("nope", 0)).code());
        assertTrue(await(client.listSessions()).isEmpty());
    }

    @Test
    void shutdownRequestStopsTheServerAndRemovesServerJson() throws Exception {
        TerminalClient client = connect();

        await(client.shutdownServer());

        assertTrue(server.awaitTermination(15, TimeUnit.SECONDS));
        assertFalse(Files.exists(dir.resolve(ServerInfoFile.FILE_NAME)));
    }

    @Test
    void pingReturnsQuickly() throws Exception {
        TerminalClient client = connect();

        assertTrue(await(client.ping()).toMillis() < 1000);
    }

    @Test
    void createExecuteAndReceiveEventsThroughTcp() throws Exception {
        TestShell.assumeAvailable();
        TerminalClient client = connect();
        EventCollector events = new EventCollector();
        client.addEventListener(events);

        Responses.CreateSession created = await(client.createSession(null, dir.toString()));
        Responses.Execute execute = await(client.execute(created.sessionId(), "Write-Output hello"));

        assertEquals(CommandKind.POWERSHELL, execute.kind());
        assertEquals(dir.toString(), created.cwd());
        assertEquals("hello\n", events.awaitFinishedStdout(created.sessionId(), 30));
        List<HistoryEntry> history = await(client.history(created.sessionId(), 10));
        assertEquals(List.of("Write-Output hello"), history.stream().map(HistoryEntry::line).toList());
        assertEquals(1, await(client.listSessions()).size());
    }

    @Test
    void secondClientAttachesToTheLiveSessionWithReplay() throws Exception {
        TestShell.assumeAvailable();
        TerminalClient first = connect();
        EventCollector firstEvents = new EventCollector();
        first.addEventListener(firstEvents);
        String sessionId = await(first.createSession(null, dir.toString())).sessionId();
        await(first.execute(sessionId, "$value = 'persisted'; Write-Output before-attach"));
        firstEvents.awaitFinishedStdout(sessionId, 30);

        TerminalClient second = connect();
        EventCollector secondEvents = new EventCollector();
        second.addEventListener(secondEvents);
        Responses.Attach attach = await(second.attach(sessionId));

        assertEquals("before-attach\n", attach.replay().stream().map(chunk -> chunk.text()).reduce("", String::concat));
        assertFalse(attach.running());
        await(second.execute(sessionId, "Write-Output $value"));
        assertEquals("persisted\n", secondEvents.awaitFinishedStdout(sessionId, 30));
        assertTrue(firstEvents.awaitFinishedStdout(sessionId, 30).endsWith("persisted\n"));
    }

    @Test
    void disconnectingTheClientKeepsTheServerAndItsSessions() throws Exception {
        TestShell.assumeAvailable();
        TerminalClient first = connect();
        EventCollector events = new EventCollector();
        first.addEventListener(events);
        String sessionId = await(first.createSession(null, dir.toString())).sessionId();
        await(first.execute(sessionId, "$kept = 99"));
        events.awaitFinishedStdout(sessionId, 30);

        first.close();
        Thread.sleep(300);
        TerminalClient second = connect();

        assertEquals(sessionId, await(second.listSessions()).get(0).id());
        EventCollector secondEvents = new EventCollector();
        second.addEventListener(secondEvents);
        await(second.attach(sessionId));
        await(second.execute(sessionId, "$kept"));
        assertEquals("99\n", secondEvents.awaitFinishedStdout(sessionId, 30));
    }

    @Test
    void cancelOverTheWireRestartsTheHostAndReportsIt() throws Exception {
        TestShell.assumeAvailable();
        TerminalClient client = connect();
        EventCollector events = new EventCollector();
        client.addEventListener(events);
        String sessionId = await(client.createSession(null, dir.toString())).sessionId();
        await(client.execute(sessionId, "Start-Sleep 30"));
        Thread.sleep(500);

        assertEquals(ErrorCode.BUSY, failure(client.execute(sessionId, "Write-Output 1")).code());
        await(client.cancel(sessionId));

        ClientEvent.HostRestartedEvent restarted = events.await(ClientEvent.HostRestartedEvent.class, 10);
        assertEquals("cancelled", restarted.reason());
        assertEquals(dir.toString(), restarted.cwd());
        events.await(ClientEvent.CommandFinishedEvent.class, 10);
        await(client.execute(sessionId, "Write-Output recovered"));
        assertTrue(events.awaitFinishedStdout(sessionId, 30).endsWith("recovered\n"));
    }

    @Test
    void closingASessionNotifiesEverySubscriber() throws Exception {
        TestShell.assumeAvailable();
        TerminalClient first = connect();
        String sessionId = await(first.createSession(null, dir.toString())).sessionId();
        TerminalClient second = connect();
        EventCollector secondEvents = new EventCollector();
        second.addEventListener(secondEvents);
        await(second.attach(sessionId));

        await(first.closeSession(sessionId));

        ClientEvent.SessionClosedEvent closed = secondEvents.await(ClientEvent.SessionClosedEvent.class, 10);
        assertEquals(sessionId, closed.sessionId());
        assertTrue(await(second.listSessions()).isEmpty());
    }

    @Test
    void stderrArrivesAsAnErrorStream() throws Exception {
        TestShell.assumeAvailable();
        TerminalClient client = connect();
        EventCollector events = new EventCollector();
        client.addEventListener(events);
        String sessionId = await(client.createSession(null, dir.toString())).sessionId();

        await(client.execute(sessionId, "Get-Item C:\\no-such-folder-psterm"));

        ClientEvent.OutputEvent error = events.await(ClientEvent.OutputEvent.class,
                event -> event.stream() == StreamKind.STDERR, 30);
        assertTrue(error.text().contains("no-such-folder-psterm"));
        assertEquals(1, events.await(ClientEvent.CommandFinishedEvent.class, 30).exitCode());
    }
}
