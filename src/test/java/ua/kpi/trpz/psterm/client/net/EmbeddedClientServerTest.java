package ua.kpi.trpz.psterm.client.net;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.file.Path;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import ua.kpi.trpz.psterm.protocol.dto.Responses;
import ua.kpi.trpz.psterm.server.app.ServerConfig;
import ua.kpi.trpz.psterm.server.net.TerminalServer;
import ua.kpi.trpz.psterm.testsupport.EventCollector;
import ua.kpi.trpz.psterm.testsupport.TestShell;
import ua.kpi.trpz.psterm.transport.PipeTransport;

/** Та сама логіка клієнта над in-memory каналом замість TCP (міст Transport). */
class EmbeddedClientServerTest {

    private static final String TOKEN = "pipe-token";

    @TempDir
    Path dir;

    private TerminalServer server;
    private TerminalClient client;

    @BeforeEach
    void connect() throws Exception {
        dir = dir.toRealPath();
        server = new TerminalServer(new ServerConfig("127.0.0.1", 0, dir, TOKEN, false));
        PipeTransport.Pair pair = PipeTransport.pair();
        server.serve(pair.second());
        client = new TerminalClient(pair.first());
    }

    @AfterEach
    void close() {
        client.close();
        server.stop();
    }

    @Test
    void helloAndProfilesWorkOverAPipe() throws Exception {
        Responses.Hello hello = client.hello(TOKEN, "pipe").get(30, TimeUnit.SECONDS);

        assertEquals(dir.toString(), hello.dataDir());
        assertEquals("Default", client.getProfile(null).get(10, TimeUnit.SECONDS).name());
    }

    @Test
    void commandsRunOverAPipe() throws Exception {
        TestShell.assumeAvailable();
        client.hello(TOKEN, "pipe").get(30, TimeUnit.SECONDS);
        EventCollector events = new EventCollector();
        client.addEventListener(events);

        String sessionId = client.createSession(null, dir.toString()).get(30, TimeUnit.SECONDS).sessionId();
        client.execute(sessionId, "Write-Output over-pipe").get(10, TimeUnit.SECONDS);

        assertEquals("over-pipe\n", events.awaitFinishedStdout(sessionId, 30));
        assertTrue(client.listSessions().get(10, TimeUnit.SECONDS).stream().anyMatch(s -> s.id().equals(sessionId)));
    }
}
