package ua.kpi.trpz.psterm.server.session;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import ua.kpi.trpz.psterm.protocol.dto.CommandKind;
import ua.kpi.trpz.psterm.protocol.dto.HistoryEntry;
import ua.kpi.trpz.psterm.protocol.dto.OutputChunk;
import ua.kpi.trpz.psterm.protocol.dto.StreamKind;
import ua.kpi.trpz.psterm.testsupport.RecordingListener;
import ua.kpi.trpz.psterm.testsupport.SessionFixture;
import ua.kpi.trpz.psterm.testsupport.TestShell;

/** Інтеграційні тести з реальним PowerShell: пропускаються, якщо він недоступний. */
class TerminalSessionIntegrationTest {

    @TempDir
    Path dir;

    private SessionFixture fixture;
    private TerminalSession session;
    private RecordingListener listener;

    @BeforeEach
    void setUp() throws IOException {
        TestShell.assumeAvailable();
        dir = dir.toRealPath();
        fixture = new SessionFixture(dir);
        session = fixture.sessions.create(null, dir.toString());
        listener = new RecordingListener();
        session.attach(listener);
    }

    @AfterEach
    void tearDown() {
        if (fixture != null) {
            fixture.close();
        }
    }

    private RecordingListener.Finished run(String line) throws InterruptedException {
        listener.clear();
        session.execute(line);
        return listener.awaitFinished(30);
    }

    private static List<ProcessHandle> hostProcesses() {
        return ProcessHandle.current().children()
                .filter(p -> p.info().command().map(c -> c.toLowerCase().contains("powershell")).orElse(false))
                .toList();
    }

    @Test
    void writeOutputReturnsTextWithLfLineEnds() throws Exception {
        RecordingListener.Finished finished = run("Write-Output 1");

        assertEquals(0, finished.exitCode());
        assertEquals("1\n", listener.text(StreamKind.STDOUT));
        assertEquals("", listener.text(StreamKind.STDERR));
    }

    @Test
    void tableOutputIsDeliveredBeforeTheCommandFinishes() throws Exception {
        Files.writeString(dir.resolve("alpha.txt"), "a");

        run("Get-ChildItem -LiteralPath '" + dir + "' | Select-Object Name, Length");

        String table = listener.text(StreamKind.STDOUT);
        assertTrue(table.contains("Name") && table.contains("alpha.txt"), table);
    }

    @Test
    void variablesAndFunctionsSurviveBetweenCommands() throws Exception {
        run("$answer = 41; function Add-One($n) { $n + 1 }");

        run("Add-One $answer");

        assertEquals("42\n", listener.text(StreamKind.STDOUT));
    }

    @Test
    void changingDirectoryUpdatesTheSessionCwd() throws Exception {
        Path sub = Files.createDirectories(dir.resolve("подкаталог"));

        RecordingListener.Finished finished = run("Set-Location -LiteralPath '" + sub + "'");

        assertEquals(sub.toString(), finished.cwd());
        assertEquals(sub, session.cwd());
        assertEquals(sub.toString(), session.info().cwd());
        run("(Get-Location).Path");
        assertEquals(sub + "\n", listener.text(StreamKind.STDOUT));
    }

    @Test
    void errorGoesToStderrWithNonZeroExitCode() throws Exception {
        RecordingListener.Finished finished = run("Get-Item C:\\no-such-folder-psterm");

        assertEquals(1, finished.exitCode());
        assertTrue(listener.text(StreamKind.STDERR).contains("no-such-folder-psterm"), listener.text(StreamKind.STDERR));
        assertEquals("", listener.text(StreamKind.STDOUT));
    }

    @Test
    void terminatingErrorDoesNotLoseTheCommandEnd() throws Exception {
        RecordingListener.Finished finished = run("throw 'boom'");

        assertEquals(1, finished.exitCode());
        assertTrue(listener.text(StreamKind.STDERR).contains("boom"));
        assertEquals(0, run("Write-Output ok").exitCode());
    }

    @Test
    void syntaxErrorIsReportedOnStderr() throws Exception {
        RecordingListener.Finished finished = run("foo bar baz(");

        assertEquals(1, finished.exitCode());
        assertFalse(listener.text(StreamKind.STDERR).isBlank());
    }

    @Test
    void unknownCommandIsReportedOnStderr() throws Exception {
        RecordingListener.Finished finished = run("no-such-command-psterm");

        assertEquals(1, finished.exitCode());
        assertTrue(listener.text(StreamKind.STDERR).contains("no-such-command-psterm"));
    }

    @Test
    void cyrillicSurvivesTheRoundTrip() throws Exception {
        run("Write-Output 'Привіт, світе! ґєї'");

        assertEquals("Привіт, світе! ґєї\n", listener.text(StreamKind.STDOUT));
    }

    @Test
    void stdoutAndStderrAreSeparatedAndNothingIsLost() throws Exception {
        run("Write-Output a; Write-Error b; Write-Output c");

        assertEquals("a\nc\n", listener.text(StreamKind.STDOUT));
        assertTrue(listener.text(StreamKind.STDERR).contains("b"));
    }

    @Test
    void outputWithoutTrailingNewlineIsDelivered() throws Exception {
        run("Write-Host -NoNewline abc");

        assertEquals("abc", listener.text(StreamKind.STDOUT));
    }

    @Test
    void endMarkersNeverLeakIntoOutput() throws Exception {
        run("Write-Output x; Write-Error y");

        assertFalse(listener.text(StreamKind.STDOUT).contains("PSTERM"));
        assertFalse(listener.text(StreamKind.STDERR).contains("PSTERM"));
    }

    @Test
    void largeOutputIsDeliveredCompletely() throws Exception {
        run("1..20000 | ForEach-Object { \"line $_\" }");

        String text = listener.text(StreamKind.STDOUT);
        assertTrue(text.startsWith("line 1\n"));
        assertTrue(text.endsWith("line 20000\n"));
        assertEquals(20000, text.lines().count());
    }

    @Test
    void emptyLineFinishesImmediatelyAndIsNotRecorded() throws Exception {
        assertEquals(CommandKind.EMPTY, session.execute("   ").kind());
        RecordingListener.Finished finished = listener.awaitFinished(10);

        assertEquals(0, finished.exitCode());
        assertTrue(fixture.history.recent(session.id(), 10).isEmpty());
    }

    @Test
    void executableRunsWithoutPowerShell() throws Exception {
        listener.clear();
        assertEquals(CommandKind.EXECUTABLE, session.execute("cmd.exe /c echo hello").kind());
        RecordingListener.Finished finished = listener.awaitFinished(20);

        assertEquals(0, finished.exitCode());
        assertEquals("hello\n", listener.text(StreamKind.STDOUT));
    }

    @Test
    void executableExitCodeIsReported() throws Exception {
        assertEquals(3, run("cmd.exe /c exit 3").exitCode());
    }

    @Test
    void executableStderrIsSeparateFromStdout() throws Exception {
        Path script = dir.resolve("both.bat");
        Files.writeString(script, "@echo off\r\necho out\r\necho err>&2\r\nexit /b 2\r\n");

        RecordingListener.Finished finished = run("\"" + script + "\"");

        assertEquals(2, finished.exitCode());
        assertEquals("out\n", listener.text(StreamKind.STDOUT));
        assertEquals("err\n", listener.text(StreamKind.STDERR));
    }

    @Test
    void missingExecutableIsReportedAsError() throws Exception {
        RecordingListener.Finished finished = run(".\\no-such-tool-psterm.exe");

        assertNotEquals(0, finished.exitCode());
        assertFalse(listener.text(StreamKind.STDERR).isBlank());
    }

    @Test
    void cancelKillsALongCommandQuicklyAndTheSessionRecovers() throws Exception {
        run("$kept = 7; Set-Location -LiteralPath '" + Files.createDirectories(dir.resolve("keep")) + "'");
        listener.clear();
        session.execute("Start-Sleep 30");
        Thread.sleep(500);
        assertTrue(session.running());

        long start = System.nanoTime();
        session.cancel();
        RecordingListener.Finished finished = listener.awaitFinished(10);
        long elapsedMs = TimeUnit.NANOSECONDS.toMillis(System.nanoTime() - start);

        assertTrue(elapsedMs <= 3000, "скасування тривало " + elapsedMs + " мс");
        assertEquals(-1, finished.exitCode());
        RecordingListener.Restart restart = listener.restarts.poll(5, TimeUnit.SECONDS);
        assertEquals("cancelled", restart.reason());
        assertEquals(dir.resolve("keep").toString(), restart.cwd());
        assertTrue(listener.text(StreamKind.INFO).contains("хост перезапущено"));
        assertFalse(session.running());

        run("(Get-Location).Path; $kept");

        assertEquals(dir.resolve("keep") + "\n", listener.text(StreamKind.STDOUT));
    }

    @Test
    void cancelStopsARunningExecutableTree() throws Exception {
        listener.clear();
        session.execute("ping.exe -n 30 127.0.0.1");
        Thread.sleep(1000);

        session.cancel();
        RecordingListener.Finished finished = listener.awaitFinished(10);

        assertNotEquals(0, finished.exitCode());
        assertTrue(listener.restarts.isEmpty(), "виконуваний файл не потребує перезапуску хоста");
        assertEquals(0, run("Write-Output alive").exitCode());
    }

    @Test
    void cancelWithoutRunningCommandDoesNothing() throws Exception {
        session.cancel();

        assertEquals(0, run("Write-Output fine").exitCode());
        assertTrue(listener.restarts.isEmpty());
    }

    @Test
    void secondCommandWhileBusyIsRejected() throws Exception {
        session.execute("Start-Sleep 30");
        Thread.sleep(300);

        assertThrows(BusyException.class, () -> session.execute("Write-Output 1"));

        session.cancel();
        listener.awaitFinished(10);
    }

    @Test
    void killedHostIsRestartedInTheSameDirectory() throws Exception {
        Path keep = Files.createDirectories(dir.resolve("where"));
        run("Set-Location -LiteralPath '" + keep + "'");
        List<ProcessHandle> hosts = hostProcesses();
        assertEquals(1, hosts.size());

        hosts.get(0).destroyForcibly();

        RecordingListener.Restart restart = listener.restarts.poll(15, TimeUnit.SECONDS);
        assertEquals("host-exited", restart.reason());
        assertEquals(keep.toString(), restart.cwd());
        run("(Get-Location).Path");
        assertEquals(keep + "\n", listener.text(StreamKind.STDOUT));
    }

    @Test
    void hostKilledDuringACommandFinishesItAndRestarts() throws Exception {
        listener.clear();
        session.execute("Start-Sleep 30");
        Thread.sleep(500);

        hostProcesses().forEach(ProcessHandle::destroyForcibly);

        RecordingListener.Finished finished = listener.awaitFinished(15);
        assertEquals(-1, finished.exitCode());
        assertEquals("host-exited", listener.restarts.poll(5, TimeUnit.SECONDS).reason());
        assertEquals(0, run("Write-Output again").exitCode());
    }

    @Test
    void exitCommandRestartsTheHost() throws Exception {
        RecordingListener.Finished finished = run("exit");

        assertEquals(-1, finished.exitCode());
        assertEquals("host-exited", listener.restarts.poll(5, TimeUnit.SECONDS).reason());
        assertEquals(0, run("Write-Output back").exitCode());
    }

    @Test
    void commandsAreRecordedInHistoryAndTheSessionRecord() throws Exception {
        Path sub = Files.createDirectories(dir.resolve("h"));
        run("Write-Output one");
        run("Set-Location -LiteralPath '" + sub + "'");
        run("Get-Item C:\\no-such-folder-psterm");

        List<HistoryEntry> history = fixture.history.recent(session.id(), 10);

        assertEquals(3, history.size());
        assertEquals("Write-Output one", history.get(0).line());
        assertEquals(0, history.get(0).exitCode());
        assertEquals(1, history.get(2).exitCode());
        assertTrue(history.get(0).durationMs() >= 0);
        assertFalse(history.get(0).startedAt().isBlank());
    }

    @Test
    void attachingLaterReplaysTheBufferedOutputInOrder() throws Exception {
        run("Write-Output first");
        run("Write-Output second");

        RecordingListener late = new RecordingListener();
        List<OutputChunk> replay = session.attach(late);

        assertEquals("first\nsecond\n", replay.stream().map(OutputChunk::text).reduce("", String::concat));
        for (int i = 1; i < replay.size(); i++) {
            assertTrue(replay.get(i).seq() > replay.get(i - 1).seq());
        }
        listener.clear();
        run("Write-Output third");
        assertEquals("third\n", late.text(StreamKind.STDOUT));
    }

    @Test
    void closeStopsTheHostAndNotifiesSubscribers() throws Exception {
        assertEquals(1, hostProcesses().size());

        assertTrue(fixture.sessions.close(session.id(), "closed-by-test"));

        assertEquals("closed-by-test", listener.closed.poll(5, TimeUnit.SECONDS));
        for (int i = 0; i < 50 && !hostProcesses().isEmpty(); i++) {
            Thread.sleep(100);
        }
        assertTrue(hostProcesses().isEmpty());
        assertTrue(fixture.sessions.find(session.id()).isEmpty());
        assertThrows(java.util.NoSuchElementException.class, () -> session.execute("Write-Output 1"));
    }

    @Test
    void startingANewSessionTakesLessThanThreeSeconds() throws Exception {
        long start = System.nanoTime();
        TerminalSession another = fixture.sessions.create(null, dir.toString());
        long elapsedMs = TimeUnit.NANOSECONDS.toMillis(System.nanoTime() - start);

        assertTrue(elapsedMs <= 3000, "старт сесії тривав " + elapsedMs + " мс");
        assertEquals(2, fixture.sessions.list().size());
        assertNotEquals(session.id(), another.id());
    }

    @Test
    void unknownStartDirectoryFallsBackToTheHomeDirectory() throws Exception {
        TerminalSession fallback = fixture.sessions.create(null, dir.resolve("does-not-exist").toString());

        assertEquals(Path.of(System.getProperty("user.home")), fallback.cwd());
    }

    @Test
    void sessionStartsInTheRequestedDirectory() {
        assertEquals(dir, session.cwd());
    }
}
