package ua.kpi.trpz.psterm.client.theme;

import java.util.Map;
import ua.kpi.trpz.psterm.client.highlight.TokenKind;

/** Світла тема Solarized з кремовим фоном. */
public final class SolarizedLightThemeFactory implements ThemeFactory {

    @Override
    public String id() {
        return "solarized";
    }

    @Override
    public String displayName() {
        return "Solarized (світла)";
    }

    @Override
    public SyntaxPalette createPalette() {
        return new SyntaxPalette(Map.ofEntries(
                Map.entry(TokenKind.COMMAND, 0x268BD2),
                Map.entry(TokenKind.PARAMETER, 0x6C71C4),
                Map.entry(TokenKind.VARIABLE, 0xCB4B16),
                Map.entry(TokenKind.STRING, 0x2AA198),
                Map.entry(TokenKind.NUMBER, 0xD33682),
                Map.entry(TokenKind.COMMENT, 0x93A1A1),
                Map.entry(TokenKind.OPERATOR, 0x586E75),
                Map.entry(TokenKind.KEYWORD, 0x859900),
                Map.entry(TokenKind.TYPE, 0xB58900),
                Map.entry(TokenKind.PATH, 0x3B8E8B),
                Map.entry(TokenKind.PLAIN, 0x657B83)));
    }

    @Override
    public SurfaceStyle createSurface() {
        return new SurfaceStyle(0xFDF6E3, 0x657B83, 0xEEE8D5, 0x586E75, 0xDC322F, 0x93A1A1);
    }

    @Override
    public PromptStyle createPrompt() {
        return new PromptStyle(0x859900, 0x268BD2);
    }
}
