package ua.kpi.trpz.psterm.client.model;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotSame;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import ua.kpi.trpz.psterm.client.highlight.TokenKind;
import ua.kpi.trpz.psterm.client.theme.ThemeRegistry;

class ProfileSettingsTest {

    private ProfileSettings settings;
    private List<ProfileSettings> notifications;

    @BeforeEach
    void setUp() {
        settings = new ProfileSettings();
        notifications = new ArrayList<>();
        settings.addChangeListener(notifications::add);
    }

    @Test
    void defaultsFollowDefaultTheme() {
        assertEquals("Default", settings.getName());
        assertEquals("light", settings.getThemeId());
        assertEquals("Consolas", settings.getFontFamily());
        assertEquals(14, settings.getFontSize());
        assertEquals(0xFFFFFF, settings.getBackgroundRgb());
        assertEquals(1100, settings.getWindowWidth());
        assertEquals(700, settings.getWindowHeight());
        assertNull(settings.getShellPath());
        assertNull(settings.getStartDir());
        assertEquals(ThemeRegistry.defaultTheme().createPalette().rgb(), settings.getSyntaxColors());
    }

    @Test
    void everyChangeNotifiesListenerWithSettings() {
        settings.setId(7);
        settings.setName("Work");
        settings.setThemeId("dark");
        settings.setFontFamily("Courier New");
        settings.setFontSize(18);
        settings.setBackgroundRgb(0x101010);
        settings.setWindowSize(800, 600);
        settings.setShellPath("C:\\pwsh.exe");
        settings.setStartDir("C:\\work");
        settings.setSyntaxColor(TokenKind.PATH, 0x112233);
        assertEquals(10, notifications.size());
        assertSame(settings, notifications.get(0));
    }

    @Test
    void unchangedValueDoesNotNotify() {
        settings.setFontSize(settings.getFontSize());
        settings.setBackgroundRgb(settings.getBackgroundRgb());
        settings.setWindowSize(settings.getWindowWidth(), settings.getWindowHeight());
        settings.setSyntaxColor(TokenKind.STRING, settings.getSyntaxColor(TokenKind.STRING));
        settings.setShellPath(null);
        assertEquals(0, notifications.size());
    }

    @Test
    void removedListenerIsNotCalled() {
        Consumer<ProfileSettings> listener = notifications::add;
        settings.addChangeListener(listener);
        settings.removeChangeListener(listener);
        settings.setFontSize(20);
        assertEquals(1, notifications.size());
    }

    @Test
    void putSyntaxColorsNotifiesOnceAndKeepsOtherKinds() {
        int commandBefore = settings.getSyntaxColor(TokenKind.COMMAND);
        settings.putSyntaxColors(Map.of(TokenKind.STRING, 0x010203, TokenKind.NUMBER, 0x040506));
        assertEquals(1, notifications.size());
        assertEquals(0x010203, settings.getSyntaxColor(TokenKind.STRING));
        assertEquals(0x040506, settings.getSyntaxColor(TokenKind.NUMBER));
        assertEquals(commandBefore, settings.getSyntaxColor(TokenKind.COMMAND));
    }

    @Test
    void syntaxColorsSnapshotIsNotLive() {
        Map<TokenKind, Integer> snapshot = settings.getSyntaxColors();
        settings.setSyntaxColor(TokenKind.TYPE, 0xABCDEF);
        assertEquals(0x267F99, snapshot.get(TokenKind.TYPE));
        assertThrows(UnsupportedOperationException.class, () -> snapshot.put(TokenKind.TYPE, 1));
    }

    @Test
    void rejectsValuesOutOfRange() {
        assertThrows(IllegalArgumentException.class, () -> settings.setFontSize(7));
        assertThrows(IllegalArgumentException.class, () -> settings.setFontSize(49));
        assertThrows(IllegalArgumentException.class, () -> settings.setWindowSize(399, 600));
        assertThrows(IllegalArgumentException.class, () -> settings.setWindowSize(800, 4321));
        assertThrows(IllegalArgumentException.class, () -> settings.setBackgroundRgb(0x1000000));
        assertThrows(IllegalArgumentException.class, () -> settings.setSyntaxColor(TokenKind.PATH, -1));
        assertEquals(0, notifications.size());
    }

    @Test
    void acceptsBoundaryValues() {
        settings.setFontSize(8);
        settings.setFontSize(48);
        settings.setWindowSize(400, 300);
        settings.setWindowSize(7680, 4320);
        assertEquals(4, notifications.size());
    }

    @Test
    void copyIsIndependentAndHasNoListeners() {
        settings.setSyntaxColor(TokenKind.KEYWORD, 0x777777);
        ProfileSettings copy = settings.copy();
        assertNotSame(settings, copy);
        assertEquals(0x777777, copy.getSyntaxColor(TokenKind.KEYWORD));
        copy.setFontSize(30);
        copy.setSyntaxColor(TokenKind.KEYWORD, 0x888888);
        assertEquals(14, settings.getFontSize());
        assertEquals(0x777777, settings.getSyntaxColor(TokenKind.KEYWORD));
        assertEquals(1, notifications.size());
    }

    @Test
    void assignFromCopiesEverythingWithSingleNotification() {
        ProfileSettings other = new ProfileSettings();
        other.setName("Other");
        other.setThemeId("dark");
        other.setFontSize(22);
        other.setShellPath("pwsh");
        other.setSyntaxColor(TokenKind.COMMAND, 0x00FF00);
        settings.assignFrom(other);
        assertEquals(1, notifications.size());
        assertEquals("Other", settings.getName());
        assertEquals("dark", settings.getThemeId());
        assertEquals(22, settings.getFontSize());
        assertEquals("pwsh", settings.getShellPath());
        assertEquals(0x00FF00, settings.getSyntaxColor(TokenKind.COMMAND));
    }
}
