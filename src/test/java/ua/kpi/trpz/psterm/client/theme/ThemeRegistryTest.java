package ua.kpi.trpz.psterm.client.theme;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.HashSet;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.MethodSource;
import ua.kpi.trpz.psterm.client.highlight.TokenKind;

class ThemeRegistryTest {

    static List<String> themeIds() {
        return ThemeRegistry.ids();
    }

    private static double luminance(int rgb) {
        double[] channels = {(rgb >> 16) & 0xFF, (rgb >> 8) & 0xFF, rgb & 0xFF};
        double[] linear = new double[3];
        for (int i = 0; i < 3; i++) {
            double c = channels[i] / 255.0;
            linear[i] = c <= 0.03928 ? c / 12.92 : Math.pow((c + 0.055) / 1.055, 2.4);
        }
        return 0.2126 * linear[0] + 0.7152 * linear[1] + 0.0722 * linear[2];
    }

    @Test
    void registersFourThemesWithUniqueIds() {
        assertEquals(List.of("light", "dark", "solarized", "contrast"), ThemeRegistry.ids());
        assertEquals(4, new HashSet<>(ThemeRegistry.ids()).size());
    }

    @Test
    void defaultThemeIsLight() {
        assertEquals("light", ThemeRegistry.defaultTheme().id());
    }

    @ParameterizedTest
    @MethodSource("themeIds")
    void getReturnsFactoryWithRequestedId(String id) {
        assertEquals(id, ThemeRegistry.get(id).id());
    }

    @Test
    void unknownThemeIsRejected() {
        assertThrows(IllegalArgumentException.class, () -> ThemeRegistry.get("neon"));
    }

    @ParameterizedTest
    @MethodSource("themeIds")
    void everyTokenKindHasAColor(String id) {
        SyntaxPalette palette = ThemeRegistry.get(id).createPalette();
        for (TokenKind kind : TokenKind.values()) {
            int color = palette.colorOf(kind);
            assertTrue(color >= 0 && color <= 0xFFFFFF, id + " " + kind);
        }
    }

    @ParameterizedTest
    @MethodSource("themeIds")
    void textIsReadableOnBackground(String id) {
        ThemeFactory theme = ThemeRegistry.get(id);
        double background = luminance(theme.createSurface().background());
        double text = luminance(theme.createPalette().colorOf(TokenKind.PLAIN));
        double ratio = (Math.max(background, text) + 0.05) / (Math.min(background, text) + 0.05);
        assertTrue(ratio >= 3.0, id + " контраст " + ratio);
    }

    @Test
    void lightThemesHaveBrightBackground() {
        assertEquals(0xFFFFFF, ThemeRegistry.get("light").createSurface().background());
        assertEquals(0xFDF6E3, ThemeRegistry.get("solarized").createSurface().background());
        assertTrue(luminance(ThemeRegistry.get("light").createSurface().background()) > 0.9);
        assertTrue(luminance(ThemeRegistry.get("solarized").createSurface().background()) > 0.9);
    }

    @Test
    void darkThemesHaveDarkBackground() {
        assertTrue(luminance(ThemeRegistry.get("dark").createSurface().background()) < 0.05);
        assertTrue(luminance(ThemeRegistry.get("contrast").createSurface().background()) < 0.05);
    }

    @Test
    void lightPaletteMatchesSpecification() {
        SyntaxPalette palette = ThemeRegistry.get("light").createPalette();
        assertEquals(0x0000CC, palette.colorOf(TokenKind.COMMAND));
        assertEquals(0x6F42C1, palette.colorOf(TokenKind.PARAMETER));
        assertEquals(0xB15A00, palette.colorOf(TokenKind.VARIABLE));
        assertEquals(0xA31515, palette.colorOf(TokenKind.STRING));
        assertEquals(0x098658, palette.colorOf(TokenKind.NUMBER));
        assertEquals(0x6A737D, palette.colorOf(TokenKind.COMMENT));
        assertEquals(0x444444, palette.colorOf(TokenKind.OPERATOR));
        assertEquals(0x0000FF, palette.colorOf(TokenKind.KEYWORD));
        assertEquals(0x267F99, palette.colorOf(TokenKind.TYPE));
        assertEquals(0x00796B, palette.colorOf(TokenKind.PATH));
        assertEquals(0x1E1E1E, palette.colorOf(TokenKind.PLAIN));
    }

    @ParameterizedTest
    @MethodSource("themeIds")
    void factoryCreatesIndependentButEqualProducts(String id) {
        ThemeFactory theme = ThemeRegistry.get(id);
        assertEquals(theme.createPalette(), theme.createPalette());
        assertEquals(theme.createSurface(), theme.createSurface());
        assertEquals(theme.createPrompt(), theme.createPrompt());
        assertSame(theme, ThemeRegistry.get(id));
    }

    @Test
    void paletteWithReplacesOneColorAndKeepsOriginalIntact() {
        SyntaxPalette original = ThemeRegistry.defaultTheme().createPalette();
        SyntaxPalette changed = original.with(TokenKind.STRING, 0x123456);
        assertEquals(0x123456, changed.colorOf(TokenKind.STRING));
        assertEquals(0xA31515, original.colorOf(TokenKind.STRING));
        assertEquals(original.colorOf(TokenKind.COMMAND), changed.colorOf(TokenKind.COMMAND));
    }

    @Test
    void paletteIsImmutableAndComplete() {
        SyntaxPalette palette = ThemeRegistry.defaultTheme().createPalette();
        assertThrows(UnsupportedOperationException.class, () -> palette.rgb().put(TokenKind.PATH, 1));
        assertThrows(IllegalArgumentException.class, () -> new SyntaxPalette(java.util.Map.of(TokenKind.PATH, 1)));
    }
}
