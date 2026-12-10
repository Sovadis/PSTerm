package ua.kpi.trpz.psterm.client.ui;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.locks.LockSupport;
import javax.swing.text.StyleConstants;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import ua.kpi.trpz.psterm.client.command.ApplyThemeCommand;
import ua.kpi.trpz.psterm.client.highlight.TokenKind;
import ua.kpi.trpz.psterm.client.model.ProfileSettings;
import ua.kpi.trpz.psterm.client.net.ClientEvent;
import ua.kpi.trpz.psterm.client.net.TerminalClient;
import ua.kpi.trpz.psterm.client.theme.ThemeRegistry;
import ua.kpi.trpz.psterm.protocol.dto.OutputChunk;
import ua.kpi.trpz.psterm.protocol.dto.StreamKind;
import ua.kpi.trpz.psterm.transport.PipeTransport;

/** Панель терміналу без сервера: запити клієнта перехоплюються на іншому кінці каналу. */
class TerminalPanelTest {

    private static final String SESSION = "s-1";

    private final List<String> requests = new CopyOnWriteArrayList<>();
    private ProfileSettings settings;
    private RecordingHost host;
    private TerminalClient client;
    private TerminalPanel panel;

    @BeforeEach
    void setUp() {
        PipeTransport.Pair pair = PipeTransport.pair();
        pair.second().setReceiver(requests::add);
        pair.second().setCloseListener(() -> { });
        pair.second().start();
        client = new TerminalClient(pair.first());
        settings = new ProfileSettings();
        host = new RecordingHost();
        panel = new TerminalPanel(client, settings, host, SESSION, "C:\\Demo");
        panel.start(List.of(), false);
    }

    @AfterEach
    void tearDown() {
        client.close();
    }

    /** Запит надходить на інший кінець каналу асинхронно, тому коротко чекаємо на нього. */
    private boolean requested(String type) {
        long deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(2);
        do {
            if (requests.stream().anyMatch(line -> line.contains("\"type\":\"" + type + "\""))) {
                return true;
            }
            LockSupport.parkNanos(10_000_000);
        } while (System.nanoTime() < deadline);
        return false;
    }

    private static ClientEvent.OutputEvent output(long seq, StreamKind stream, String text) {
        return new ClientEvent.OutputEvent(SESSION, seq, stream, text);
    }

    private int colorAt(int offset) {
        return StyleConstants.getForeground(panel.document().getCharacterElement(offset).getAttributes())
                .getRGB() & 0xFFFFFF;
    }

    @Test
    void startShowsThePromptWithTheCurrentDirectory() {
        assertEquals("PS C:\\Demo> ", panel.documentText());
        assertTrue(panel.isIdle());
    }

    @Test
    void outputArrivesBeforeThePromptAndKeepsTheTypedInput() {
        panel.typeText("Get-Da");

        panel.onEvent(output(1, StreamKind.STDOUT, "hello\n"));

        assertEquals("hello\nPS C:\\Demo> Get-Da", panel.documentText());
    }

    @Test
    void outputWithoutTrailingLineBreakDoesNotGlueToThePrompt() {
        panel.onEvent(output(1, StreamKind.STDOUT, "tail"));

        assertEquals("tail\nPS C:\\Demo> ", panel.documentText());
    }

    @Test
    void replayIsShownOnceAndOlderEventsAreIgnored() {
        TerminalPanel restored = new TerminalPanel(client, settings, host, SESSION, "C:\\Demo");

        restored.start(List.of(new OutputChunk(1, StreamKind.STDOUT, "a\n"), new OutputChunk(2, StreamKind.STDOUT, "b\n")),
                false);
        restored.onEvent(output(2, StreamKind.STDOUT, "b\n"));
        restored.onEvent(output(3, StreamKind.STDOUT, "c\n"));

        assertEquals("a\nb\n[відновлено буфер виводу сесії]\nc\nPS C:\\Demo> ", restored.documentText());
    }

    @Test
    void sessionStillRunningAfterReplayShowsNoPromptUntilItFinishes() {
        TerminalPanel restored = new TerminalPanel(client, settings, host, SESSION, "C:\\Demo");

        restored.start(List.of(new OutputChunk(1, StreamKind.STDOUT, "working\n")), true);

        assertFalse(restored.isIdle());
        restored.onEvent(new ClientEvent.CommandFinishedEvent(SESSION, 1, 0, "C:\\Next", 5));
        assertTrue(restored.documentText().endsWith("PS C:\\Next> "));
    }

    @Test
    void commandIsSentToTheServerAndInputIsBlockedUntilItFinishes() throws Exception {
        panel.runCommand("Get-Date");

        assertTrue(requested("session.execute"));
        assertFalse(panel.isIdle());
        assertEquals("PS C:\\Demo> Get-Date\n", panel.documentText());

        panel.typeText("ignored");
        assertEquals("PS C:\\Demo> Get-Date\n", panel.documentText());

        panel.onEvent(output(1, StreamKind.STDOUT, "today\n"));
        panel.onEvent(new ClientEvent.CommandFinishedEvent(SESSION, 1, 0, "C:\\Demo\\docs", 12));

        assertTrue(panel.isIdle());
        assertEquals("PS C:\\Demo> Get-Date\ntoday\nPS C:\\Demo\\docs> ", panel.documentText());
        assertEquals("C:\\Demo\\docs", panel.cwd());
        assertTrue(host.events.contains("changed"));
    }

    @Test
    void emptyLineOnlyShowsAnotherPrompt() {
        panel.runCommand("   ");

        assertFalse(requested("session.execute"));
        assertTrue(panel.isIdle());
        assertEquals(2, panel.document().getDefaultRootElement().getElementCount());
    }

    @Test
    void uiCommandsAreInterpretedLocallyAndNeverSentToTheServer() {
        panel.runCommand(":theme dark; :font 16");

        assertFalse(requested("session.execute"));
        assertEquals(List.of("theme dark", "font 16"), host.ui.calls);
        assertTrue(panel.isIdle());
    }

    @Test
    void helpIsPrintedThroughTheContext() {
        panel.runCommand(":help");

        assertTrue(host.ui.calls.get(0).startsWith("print :theme"));
    }

    @Test
    void parseErrorsAreShownInTheErrorColor() {
        panel.runCommand(":bogus");

        String text = panel.documentText();
        int at = text.indexOf("Невідома команда");
        assertTrue(at > 0, text);
        assertEquals(ThemeRegistry.defaultTheme().createSurface().errorForeground(), colorAt(at));
        assertTrue(panel.isIdle());
    }

    @Test
    void streamsUseDifferentColors() {
        panel.onEvent(output(1, StreamKind.STDOUT, "out\n"));
        panel.onEvent(output(2, StreamKind.STDERR, "err\n"));
        panel.onEvent(output(3, StreamKind.INFO, "info\n"));

        var surface = ThemeRegistry.defaultTheme().createSurface();
        assertEquals(surface.foreground(), colorAt(0));
        assertEquals(surface.errorForeground(), colorAt(4));
        assertEquals(surface.infoForeground(), colorAt(8));
    }

    @Test
    void ctrlCCancelsARunningCommand() {
        panel.runCommand("Start-Sleep 30");

        panel.cancelOrCopy();

        assertTrue(requested("session.cancel"));
    }

    @Test
    void ctrlCWithoutRunningCommandClearsTheInputLine() {
        panel.typeText("half-typed");

        panel.cancelOrCopy();

        assertEquals("PS C:\\Demo> ", panel.documentText());
        assertFalse(requested("session.cancel"));
    }

    @Test
    void changingTheThemeRecolorsAlreadyPrintedText() {
        panel.onEvent(output(1, StreamKind.STDERR, "err\n"));

        new ApplyThemeCommand(settings, ThemeRegistry.get("solarized")).execute();

        assertEquals(ThemeRegistry.get("solarized").createSurface().errorForeground(), colorAt(0));
    }

    @Test
    void changingATokenColorRecolorsTheInputLine() {
        panel.typeText("Get-Date");

        settings.setSyntaxColor(TokenKind.COMMAND, 0x123456);

        assertEquals(0x123456, colorAt("PS C:\\Demo> ".length()));
    }

    @Test
    void changingTheFontSizeRestylesTheDocument() {
        panel.onEvent(output(1, StreamKind.STDOUT, "text\n"));

        settings.setFontSize(20);

        assertEquals(20, StyleConstants.getFontSize(panel.document().getCharacterElement(0).getAttributes()));
    }

    @Test
    void clearOutputKeepsThePromptAndTheTypedInput() {
        panel.onEvent(output(1, StreamKind.STDOUT, "old\n"));
        panel.typeText("keep");

        panel.clearOutput();

        assertEquals("PS C:\\Demo> keep", panel.documentText());
    }

    @Test
    void outputIsTrimmedToTheLineLimit() {
        panel.onEvent(output(1, StreamKind.STDOUT, "x\n".repeat(TerminalPanel.MAX_LINES + 500)));

        assertTrue(panel.document().getDefaultRootElement().getElementCount() <= TerminalPanel.MAX_LINES + 1);
        assertTrue(panel.documentText().endsWith("PS C:\\Demo> "));
    }

    @Test
    void historyCommandListsEnteredLines() {
        panel.runCommand(":bogus");
        panel.showHistory();

        assertTrue(panel.documentText().contains("   1  :bogus"));
    }

    @Test
    void closedSessionStopsTheInput() {
        panel.onEvent(new ClientEvent.SessionClosedEvent(SESSION, "закрито"));

        panel.typeText("abc");

        assertTrue(panel.documentText().contains("Сесію закрито: закрито"));
        assertFalse(panel.isIdle() && panel.documentText().endsWith("abc"));
    }

    @Test
    void lostConnectionIsReportedInThePane() {
        panel.onEvent(new ClientEvent.ConnectionLostEvent("З'єднання із сервером втрачено"));

        assertTrue(panel.documentText().contains("З'єднання із сервером втрачено"));
    }

    @Test
    void hostRestartUpdatesTheDirectory() {
        panel.onEvent(new ClientEvent.HostRestartedEvent(SESSION, "C:\\Back", "killed"));

        assertEquals("C:\\Back", panel.cwd());
    }
}
