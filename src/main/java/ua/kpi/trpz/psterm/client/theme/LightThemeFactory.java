package ua.kpi.trpz.psterm.client.theme;

import java.util.Map;
import ua.kpi.trpz.psterm.client.highlight.TokenKind;

/** Світла тема з білим фоном. */
public final class LightThemeFactory implements ThemeFactory {

    @Override
    public String id() {
        return "light";
    }

    @Override
    public String displayName() {
        return "Світла";
    }

    @Override
    public SyntaxPalette createPalette() {
        return new SyntaxPalette(Map.ofEntries(
                Map.entry(TokenKind.COMMAND, 0x0000CC),
                Map.entry(TokenKind.PARAMETER, 0x6F42C1),
                Map.entry(TokenKind.VARIABLE, 0xB15A00),
                Map.entry(TokenKind.STRING, 0xA31515),
                Map.entry(TokenKind.NUMBER, 0x098658),
                Map.entry(TokenKind.COMMENT, 0x6A737D),
                Map.entry(TokenKind.OPERATOR, 0x444444),
                Map.entry(TokenKind.KEYWORD, 0x0000FF),
                Map.entry(TokenKind.TYPE, 0x267F99),
                Map.entry(TokenKind.PATH, 0x00796B),
                Map.entry(TokenKind.PLAIN, 0x1E1E1E)));
    }

    @Override
    public SurfaceStyle createSurface() {
        return new SurfaceStyle(0xFFFFFF, 0x1E1E1E, 0xADD6FF, 0x000000, 0xCD3131, 0x6A737D);
    }

    @Override
    public PromptStyle createPrompt() {
        return new PromptStyle(0x2E7D32, 0x005A9E);
    }
}
