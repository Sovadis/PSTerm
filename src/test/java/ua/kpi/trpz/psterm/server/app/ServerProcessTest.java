package ua.kpi.trpz.psterm.server.app;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import ua.kpi.trpz.psterm.client.net.TerminalClient;

/** Запускає справжній процес {@link ServerMain} і перевіряє автономний та вбудований режими. */
class ServerProcessTest {

    private static final String TOKEN = "process-token";

    @TempDir
    Path dir;

    private Process process;

    @AfterEach
    void killServer() throws InterruptedException {
        if (process != null && process.isAlive()) {
            process.destroyForcibly();
            process.waitFor(10, TimeUnit.SECONDS);
        }
    }

    private void launch(String... extraArgs) throws IOException {
        List<String> command = new ArrayList<>(List.of(
                Path.of(System.getProperty("java.home"), "bin", "java").toString(),
                "-Dfile.encoding=UTF-8", "-cp", System.getProperty("java.class.path"), ServerMain.class.getName(),
                "--port", "0", "--token", TOKEN, "--data-dir", dir.toString()));
        command.addAll(List.of(extraArgs));
        process = new ProcessBuilder(command)
                .redirectErrorStream(true)
                .redirectOutput(dir.resolve("server.out").toFile())
                .start();
    }

    private ServerInfoFile.Info awaitInfo() throws InterruptedException {
        for (int i = 0; i < 300; i++) {
            var info = ServerInfoFile.read(dir);
            if (info.isPresent()) {
                return info.get();
            }
            Thread.sleep(100);
        }
        throw new AssertionError("server.json не з'явився; вивід: " + readOutput());
    }

    private String readOutput() {
        try {
            return Files.readString(dir.resolve("server.out"));
        } catch (IOException e) {
            return "<немає>";
        }
    }

    private TerminalClient connect(ServerInfoFile.Info info) throws Exception {
        TerminalClient client = TerminalClient.connect(info.host(), info.port());
        client.hello(info.token(), "process-test").get(30, TimeUnit.SECONDS);
        return client;
    }

    @Test
    void exitWhenIdleServerStopsAfterTheLastClientDisconnects() throws Exception {
        launch("--exit-when-idle");
        ServerInfoFile.Info info = awaitInfo();
        TerminalClient client = connect(info);
        client.ping().get(10, TimeUnit.SECONDS);
        assertTrue(process.isAlive());

        long disconnectedAt = System.nanoTime();
        client.close();

        assertTrue(process.waitFor(30, TimeUnit.SECONDS), "сервер мав завершитися; вивід: " + readOutput());
        long seconds = TimeUnit.NANOSECONDS.toSeconds(System.nanoTime() - disconnectedAt);
        assertTrue(seconds >= 4, "сервер завершився занадто рано: " + seconds + " с");
        assertFalse(Files.exists(dir.resolve(ServerInfoFile.FILE_NAME)));
    }

    @Test
    void reconnectingWithinTheGracePeriodCancelsTheShutdown() throws Exception {
        launch("--exit-when-idle");
        ServerInfoFile.Info info = awaitInfo();
        connect(info).close();
        Thread.sleep(1000);

        TerminalClient again = connect(info);

        assertFalse(process.waitFor(7, TimeUnit.SECONDS));
        again.ping().get(10, TimeUnit.SECONDS);
        again.shutdownServer().get(10, TimeUnit.SECONDS);
        assertTrue(process.waitFor(30, TimeUnit.SECONDS));
        again.close();
    }

    @Test
    void standaloneServerSurvivesTheClientAndStopsOnRequest() throws Exception {
        launch();
        ServerInfoFile.Info info = awaitInfo();
        assertEquals(process.pid(), info.pid());
        assertEquals("127.0.0.1", info.host());
        connect(info).close();

        assertFalse(process.waitFor(7, TimeUnit.SECONDS), "автономний сервер не має завершуватися");

        TerminalClient again = connect(info);
        again.shutdownServer().get(10, TimeUnit.SECONDS);
        assertTrue(process.waitFor(30, TimeUnit.SECONDS));
        again.close();
    }

    @Test
    void invalidArgumentsExitWithUsageMessage() throws Exception {
        List<String> command = List.of(Path.of(System.getProperty("java.home"), "bin", "java").toString(), "-cp",
                System.getProperty("java.class.path"), ServerMain.class.getName(), "--bogus");
        process = new ProcessBuilder(command).redirectErrorStream(true).start();
        String output = new String(process.getInputStream().readAllBytes(), java.nio.charset.StandardCharsets.UTF_8);

        assertEquals(2, process.waitFor());
        assertTrue(output.contains("--bogus"), output);
    }
}
