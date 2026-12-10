package ua.kpi.trpz.psterm.client.command;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import ua.kpi.trpz.psterm.client.highlight.TokenKind;
import ua.kpi.trpz.psterm.client.model.ProfileSettings;
import ua.kpi.trpz.psterm.client.theme.ThemeRegistry;

class SettingsCommandsTest {

    private ProfileSettings settings;
    private final CommandHistory history = new CommandHistory();
    private final List<ProfileSettings> notifications = new ArrayList<>();

    @BeforeEach
    void setUp() {
        settings = new ProfileSettings();
        settings.addChangeListener(notifications::add);
    }

    @Test
    void tokenColorCanBeChangedUndoneAndRedone() {
        int original = settings.getSyntaxColor(TokenKind.VARIABLE);
        history.execute(new SetTokenColorCommand(settings, TokenKind.VARIABLE, 0x112233));
        assertEquals(0x112233, settings.getSyntaxColor(TokenKind.VARIABLE));
        history.undo();
        assertEquals(original, settings.getSyntaxColor(TokenKind.VARIABLE));
        history.redo();
        assertEquals(0x112233, settings.getSyntaxColor(TokenKind.VARIABLE));
    }

    @Test
    void backgroundCanBeChangedAndUndone() {
        history.execute(new SetBackgroundCommand(settings, 0xFAFAFA));
        assertEquals(0xFAFAFA, settings.getBackgroundRgb());
        history.undo();
        assertEquals(0xFFFFFF, settings.getBackgroundRgb());
    }

    @Test
    void fontFamilyAndSizeAreRestoredTogether() {
        history.execute(new SetFontCommand(settings, "Courier New", 20));
        assertEquals("Courier New", settings.getFontFamily());
        assertEquals(20, settings.getFontSize());
        history.undo();
        assertEquals("Consolas", settings.getFontFamily());
        assertEquals(14, settings.getFontSize());
        history.redo();
        assertEquals(20, settings.getFontSize());
    }

    @Test
    void windowSizeCanBeChangedAndUndone() {
        history.execute(new SetWindowSizeCommand(settings, 900, 500));
        assertEquals(900, settings.getWindowWidth());
        assertEquals(500, settings.getWindowHeight());
        history.undo();
        assertEquals(1100, settings.getWindowWidth());
        assertEquals(700, settings.getWindowHeight());
    }

    @Test
    void themeReplacesIdBackgroundAndPalette() {
        history.execute(new ApplyThemeCommand(settings, ThemeRegistry.get("solarized")));
        assertEquals("solarized", settings.getThemeId());
        assertEquals(0xFDF6E3, settings.getBackgroundRgb());
        assertEquals(ThemeRegistry.get("solarized").createPalette().rgb(), settings.getSyntaxColors());
    }

    @Test
    void themeDiscardsCustomColorsAndUndoRestoresThem() {
        settings.setBackgroundRgb(0xEEEEEE);
        settings.setSyntaxColor(TokenKind.COMMAND, 0x00AA00);
        history.execute(new ApplyThemeCommand(settings, ThemeRegistry.get("dark")));
        assertEquals(0x1E1E1E, settings.getBackgroundRgb());
        history.undo();
        assertEquals("light", settings.getThemeId());
        assertEquals(0xEEEEEE, settings.getBackgroundRgb());
        assertEquals(0x00AA00, settings.getSyntaxColor(TokenKind.COMMAND));
        history.redo();
        assertEquals("dark", settings.getThemeId());
    }

    @Test
    void themeKeepsFontAndWindowSize() {
        settings.setFontSize(20);
        history.execute(new ApplyThemeCommand(settings, ThemeRegistry.get("contrast")));
        assertEquals(20, settings.getFontSize());
        assertEquals(1100, settings.getWindowWidth());
    }

    @Test
    void themeIsAppliedWithSingleNotification() {
        history.execute(new ApplyThemeCommand(settings, ThemeRegistry.get("dark")));
        assertEquals(1, notifications.size());
        history.undo();
        assertEquals(2, notifications.size());
    }

    @Test
    void commandsNotifySettingsListeners() {
        history.execute(new SetFontCommand(settings, "Consolas", 16));
        history.undo();
        assertEquals(2, notifications.size());
    }

    @Test
    void everyCommandHasDescription() {
        List<UndoableCommand> commands = List.of(
                new SetTokenColorCommand(settings, TokenKind.PATH, 1),
                new SetBackgroundCommand(settings, 1),
                new SetFontCommand(settings, "Consolas", 12),
                new SetWindowSizeCommand(settings, 800, 600),
                new ApplyThemeCommand(settings, ThemeRegistry.defaultTheme()));
        for (UndoableCommand command : commands) {
            assertFalse(command.description().isBlank());
        }
        assertTrue(commands.get(0).description().contains("PATH"));
    }
}
