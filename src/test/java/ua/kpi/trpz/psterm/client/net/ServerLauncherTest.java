package ua.kpi.trpz.psterm.client.net;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.nio.file.Path;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import ua.kpi.trpz.psterm.server.app.ServerConfig;
import ua.kpi.trpz.psterm.server.app.ServerInfoFile;
import ua.kpi.trpz.psterm.server.net.TerminalServer;

class ServerLauncherTest {

    private static final String TOKEN = "launcher-token";

    @TempDir
    Path dir;

    private TerminalServer server;

    @BeforeEach
    void setUp() throws IOException {
        dir = dir.toRealPath();
    }

    @AfterEach
    void tearDown() {
        if (server != null) {
            server.stop();
        }
    }

    private void startServer() throws IOException {
        server = new TerminalServer(new ServerConfig("127.0.0.1", 0, dir, TOKEN, false));
        server.start();
    }

    @Test
    void explicitServerAndTokenAreUsed() throws Exception {
        startServer();

        ServerLauncher.Connection connection = ServerLauncher.connect(
                new String[] {"--server", "127.0.0.1:" + server.port(), "--token", TOKEN});

        assertEquals(dir.toString(), connection.hello().dataDir());
        assertEquals(ConnectionState.AUTHENTICATED, connection.client().state());
        connection.client().close();
    }

    @Test
    void wrongTokenFailsWithIoException() throws Exception {
        startServer();

        IOException e = assertThrows(IOException.class, () -> ServerLauncher.connect(
                new String[] {"--server", "127.0.0.1:" + server.port(), "--token", "bad"}));

        assertTrue(e.getMessage().contains("відхилив"), e.getMessage());
    }

    @Test
    void invalidArgumentsAreRejected() {
        assertThrows(IllegalArgumentException.class, () -> ServerLauncher.connect(new String[] {"--server", "host:1"}));
        assertThrows(IllegalArgumentException.class,
                () -> ServerLauncher.connect(new String[] {"--server", "nocolon", "--token", "t"}));
        assertThrows(IllegalArgumentException.class, () -> ServerLauncher.connect(new String[] {"--bogus"}));
        assertThrows(IllegalArgumentException.class, () -> ServerLauncher.connect(new String[] {"--token"}));
    }

    @Test
    void runningServerFromServerJsonIsReused() throws Exception {
        startServer();

        ServerLauncher.Connection connection = ServerLauncher.connect(new String[] {"--data-dir", dir.toString()});

        assertEquals(ProcessHandle.current().pid(), ServerInfoFile.read(dir).orElseThrow().pid());
        assertTrue(connection.client().ping().get(10, TimeUnit.SECONDS).toMillis() < 1000);
        connection.client().close();
    }

    @Test
    void staleServerJsonLeadsToAnEmbeddedServerThatExitsWhenIdle() throws Exception {
        ServerInfoFile.write(dir, new ServerInfoFile.Info("127.0.0.1", 1, "stale", 1));

        ServerLauncher.Connection connection = ServerLauncher.connect(new String[] {"--data-dir", dir.toString()});

        ServerInfoFile.Info info = ServerInfoFile.read(dir).orElseThrow();
        assertNotEquals(1, info.pid());
        assertNotEquals(ProcessHandle.current().pid(), info.pid());
        assertTrue(connection.client().ping().get(10, TimeUnit.SECONDS).toMillis() < 1000);
        ProcessHandle child = ProcessHandle.of(info.pid()).orElseThrow();
        assertTrue(child.isAlive());

        connection.client().close();

        try {
            child.onExit().get(40, TimeUnit.SECONDS);
        } finally {
            child.destroyForcibly();
        }
        assertTrue(ServerInfoFile.read(dir).isEmpty());
    }
}
