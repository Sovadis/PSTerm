package ua.kpi.trpz.psterm.server.app;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.file.Files;
import java.nio.file.Path;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class ServerConfigTest {

    @TempDir
    Path dir;

    @Test
    void defaultsListenOnLoopbackWithRandomPortAndGeneratedToken() {
        ServerConfig config = ServerConfig.parse(new String[] {"--data-dir", dir.toString()});

        assertEquals("127.0.0.1", config.host());
        assertEquals(0, config.port());
        assertFalse(config.exitWhenIdle());
        assertEquals(dir.toAbsolutePath(), config.dataDir());
        assertEquals(32, config.token().length());
    }

    @Test
    void allOptionsAreParsed() {
        ServerConfig config = ServerConfig.parse(new String[] {"--port", "4567", "--data-dir", dir.resolve("d").toString(),
                "--token", "abc", "--exit-when-idle", "--host", "0.0.0.0"});

        assertEquals(4567, config.port());
        assertEquals("abc", config.token());
        assertTrue(config.exitWhenIdle());
        assertEquals("0.0.0.0", config.host());
        assertTrue(Files.isDirectory(dir.resolve("d")));
    }

    @Test
    void generatedTokensAre128BitAndDiffer() {
        String first = ServerConfig.randomToken();
        String second = ServerConfig.randomToken();

        assertEquals(32, first.length());
        assertTrue(first.matches("[0-9a-f]{32}"));
        assertNotEquals(first, second);
    }

    @Test
    void invalidArgumentsAreRejected() {
        assertThrows(IllegalArgumentException.class, () -> ServerConfig.parse(new String[] {"--bogus"}));
        assertThrows(IllegalArgumentException.class, () -> ServerConfig.parse(new String[] {"--port"}));
        assertThrows(IllegalArgumentException.class, () -> ServerConfig.parse(new String[] {"--port", "abc"}));
        assertThrows(IllegalArgumentException.class, () -> ServerConfig.parse(new String[] {"--port", "70000"}));
    }
}
