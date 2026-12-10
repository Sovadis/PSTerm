package ua.kpi.trpz.psterm.client.ui;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assumptions.assumeFalse;

import java.awt.GraphicsEnvironment;
import java.awt.event.InputEvent;
import java.awt.event.KeyEvent;
import java.awt.image.BufferedImage;
import java.nio.file.Path;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import ua.kpi.trpz.psterm.client.net.TerminalClient;
import ua.kpi.trpz.psterm.protocol.dto.ProfileDto;
import ua.kpi.trpz.psterm.protocol.dto.Responses;
import ua.kpi.trpz.psterm.server.app.ServerConfig;
import ua.kpi.trpz.psterm.server.net.TerminalServer;
import ua.kpi.trpz.psterm.testsupport.TestShell;
import ua.kpi.trpz.psterm.transport.PipeTransport;

/** Дим-тест: справжнє вікно клієнта без показу на екрані працює з сервером і справжнім PowerShell. */
class MainWindowSmokeTest {

    private static final String TOKEN = "smoke";

    @TempDir
    Path dir;

    private TerminalServer server;
    private UiDriver window;

    @BeforeEach
    void setUp() {
        assumeFalse(GraphicsEnvironment.isHeadless(), "потрібне графічне середовище");
        TestShell.assumeAvailable();
        server = new TerminalServer(new ServerConfig("127.0.0.1", 0, dir, TOKEN, false));
    }

    @AfterEach
    void tearDown() throws Exception {
        if (window != null) {
            window.close();
        }
        if (server != null) {
            server.stop();
        }
    }

    private UiDriver open() throws Exception {
        PipeTransport.Pair pair = PipeTransport.pair();
        server.serve(pair.second());
        TerminalClient client = new TerminalClient(pair.first());
        Responses.Hello hello = client.hello(TOKEN, "smoke").get(30, TimeUnit.SECONDS);
        ProfileDto profile = client.getProfile(null).get(10, TimeUnit.SECONDS);
        return new UiDriver(client, hello, profile);
    }

    @Test
    void commandsRunAndTheLayoutSurvivesReopeningTheWindow() throws Exception {
        window = open();
        window.run("Write-Output smoke-ok");
        window.run("$answer = 41 + 1");
        window.run(":split v");
        assertEquals(2, window.panels().size());
        window.runIn(1, "Write-Output second-pane");
        window.close();

        window = open();

        assertEquals(2, window.panels().size());
        window.runIn(0, "$answer");
        assertTrue(window.activeText().contains("smoke-ok"), window.activeText());
        assertTrue(window.activeText().endsWith("42\nPS " + window.panels().get(0).cwd() + "> "), window.activeText());
        window.runIn(1, "Write-Output again");
        assertTrue(window.activeText().contains("second-pane"));
    }

    @Test
    void hotkeysManageTabsAndPanes() throws Exception {
        window = open();
        window.showOffscreen();
        int ctrlShift = InputEvent.CTRL_DOWN_MASK | InputEvent.SHIFT_DOWN_MASK;

        assertTrue(window.press(KeyEvent.VK_T, ctrlShift));
        window.settleAt(2);
        assertEquals(2, window.tabCount());
        assertEquals(1, window.selectedTab());

        assertTrue(window.press(KeyEvent.VK_TAB, InputEvent.CTRL_DOWN_MASK));
        assertEquals(0, window.selectedTab());

        assertTrue(window.press(KeyEvent.VK_D, ctrlShift));
        window.settleAt(3);
        assertEquals(3, window.paneCount());
        assertTrue(window.press(KeyEvent.VK_E, ctrlShift));
        window.settleAt(4);
        assertEquals(4, window.paneCount());

        assertTrue(window.press(KeyEvent.VK_W, ctrlShift));
        assertEquals(3, window.paneCount());
        assertEquals(2, window.tabCount());
        assertTrue(window.press(KeyEvent.VK_TAB, ctrlShift));
        assertEquals(1, window.selectedTab());
    }

    @Test
    void ctrlCCancelsAndArrowsRecallHistory() throws Exception {
        window = open();
        window.showOffscreen();
        window.run("Write-Output first");
        window.start("Start-Sleep 30");
        Thread.sleep(700);

        assertTrue(window.press(KeyEvent.VK_C, InputEvent.CTRL_DOWN_MASK));
        window.settleAt(1);
        assertTrue(window.activeText().contains("[хост перезапущено"), window.activeText());

        window.press(KeyEvent.VK_UP, 0);
        assertEquals("Start-Sleep 30", window.inputText());
        window.press(KeyEvent.VK_UP, 0);
        assertEquals("Write-Output first", window.inputText());
        window.press(KeyEvent.VK_DOWN, 0);
        assertEquals("Start-Sleep 30", window.inputText());
        assertTrue(window.press(KeyEvent.VK_L, InputEvent.CTRL_DOWN_MASK));
        assertFalse(window.activeText().contains("first"), window.activeText());
    }

    @Test
    void lostConnectionIsShownInThePaneAndTheWindowSurvives() throws Exception {
        window = open();
        window.run("Write-Output before");

        server.stop();

        long deadline = System.currentTimeMillis() + 10_000;
        while (!window.activeText().contains("втрачено") && System.currentTimeMillis() < deadline) {
            Thread.sleep(50);
        }
        assertTrue(window.activeText().contains("З'єднання із сервером втрачено"), window.activeText());
        assertTrue(window.activeText().contains("before"));
        assertEquals(1, window.paneCount());
    }

    @Test
    void windowAndSettingsDialogCanBeRendered() throws Exception {
        window = open();
        window.run("Get-Location");

        BufferedImage main = window.windowImage();
        BufferedImage settings = window.settingsImage();

        assertTrue(main.getWidth() > 400 && main.getHeight() > 300);
        assertTrue(settings.getWidth() > 200 && settings.getHeight() > 200);
    }

    @Test
    void uiCommandsChangeThePersistedProfile() throws Exception {
        window = open();
        window.run(":theme solarized; :font 18");
        window.close();

        window = open();

        TerminalClient client = new TerminalClient(connectPair());
        client.hello(TOKEN, "check").get(30, TimeUnit.SECONDS);
        ProfileDto profile = client.getProfile(null).get(10, TimeUnit.SECONDS);
        client.close();
        assertEquals("solarized", profile.theme());
        assertEquals(18, profile.fontSize());
    }

    private PipeTransport connectPair() {
        PipeTransport.Pair pair = PipeTransport.pair();
        server.serve(pair.second());
        return pair.first();
    }
}
