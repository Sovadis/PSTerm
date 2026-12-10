package ua.kpi.trpz.psterm.client.ui;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.LinkedHashMap;
import java.util.Map;
import org.junit.jupiter.api.Test;
import ua.kpi.trpz.psterm.client.highlight.TokenKind;
import ua.kpi.trpz.psterm.client.model.ProfileSettings;
import ua.kpi.trpz.psterm.client.theme.ThemeRegistry;
import ua.kpi.trpz.psterm.protocol.dto.ProfileDto;

class ProfileMapperTest {

    private static ProfileDto dto(String theme, Map<String, Integer> colors) {
        return new ProfileDto(7L, "Work", theme, "Courier New", 16, 0xFDF6E3, 900, 600, "C:\\pwsh.exe", "C:\\Demo",
                true, colors);
    }

    @Test
    void settingsTakeAllValuesFromTheDto() {
        ProfileSettings settings = ProfileMapper.toSettings(dto("solarized", Map.of("KEYWORD", 0xCC0000)));

        assertEquals(7, settings.getId());
        assertEquals("Work", settings.getName());
        assertEquals("solarized", settings.getThemeId());
        assertEquals("Courier New", settings.getFontFamily());
        assertEquals(16, settings.getFontSize());
        assertEquals(0xFDF6E3, settings.getBackgroundRgb());
        assertEquals(900, settings.getWindowWidth());
        assertEquals(600, settings.getWindowHeight());
        assertEquals("C:\\pwsh.exe", settings.getShellPath());
        assertEquals("C:\\Demo", settings.getStartDir());
        assertEquals(0xCC0000, settings.getSyntaxColor(TokenKind.KEYWORD));
    }

    @Test
    void kindsMissingFromTheDtoKeepTheThemeColors() {
        ProfileSettings settings = ProfileMapper.toSettings(dto("solarized", Map.of("KEYWORD", 0xCC0000)));

        int solarizedCommand = ThemeRegistry.get("solarized").createPalette().colorOf(TokenKind.COMMAND);
        int solarizedPlain = ThemeRegistry.get("solarized").createPalette().colorOf(TokenKind.PLAIN);
        assertEquals(solarizedCommand, settings.getSyntaxColor(TokenKind.COMMAND));
        assertEquals(solarizedPlain, settings.getSyntaxColor(TokenKind.PLAIN));
    }

    @Test
    void unknownThemeFallsBackToTheDefaultOne() {
        ProfileSettings settings = ProfileMapper.toSettings(dto("neon", Map.of()));

        assertEquals(ThemeRegistry.defaultTheme().id(), settings.getThemeId());
    }

    @Test
    void unknownTokenKindsAreIgnored() {
        Map<String, Integer> colors = new LinkedHashMap<>();
        colors.put("FUTURE_KIND", 0x123456);
        colors.put("STRING", 0x654321);

        ProfileSettings settings = ProfileMapper.toSettings(dto("light", colors));

        assertEquals(0x654321, settings.getSyntaxColor(TokenKind.STRING));
    }

    @Test
    void dtoRoundTripsAndOmitsThePlainColor() {
        ProfileSettings settings = ProfileMapper.toSettings(dto("light", Map.of("TYPE", 0x112233)));

        ProfileDto back = ProfileMapper.toDto(settings);

        assertEquals(7L, back.id());
        assertEquals("light", back.theme());
        assertEquals(0x112233, back.syntaxColors().get("TYPE"));
        assertEquals(TokenKind.values().length - 1, back.syntaxColors().size());
        assertFalse(back.syntaxColors().containsKey("PLAIN"));
        assertTrue(back.isDefault());
    }

    @Test
    void newSettingsWithoutIdProduceDtoWithoutId() {
        assertNull(ProfileMapper.toDto(new ProfileSettings()).id());
    }
}
