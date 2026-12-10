package ua.kpi.trpz.psterm.client.theme;

import java.util.Map;
import ua.kpi.trpz.psterm.client.highlight.TokenKind;

/** Темна тема. */
public final class DarkThemeFactory implements ThemeFactory {

    @Override
    public String id() {
        return "dark";
    }

    @Override
    public String displayName() {
        return "Темна";
    }

    @Override
    public SyntaxPalette createPalette() {
        return new SyntaxPalette(Map.ofEntries(
                Map.entry(TokenKind.COMMAND, 0xDCDCAA),
                Map.entry(TokenKind.PARAMETER, 0xC586C0),
                Map.entry(TokenKind.VARIABLE, 0x9CDCFE),
                Map.entry(TokenKind.STRING, 0xCE9178),
                Map.entry(TokenKind.NUMBER, 0xB5CEA8),
                Map.entry(TokenKind.COMMENT, 0x6A9955),
                Map.entry(TokenKind.OPERATOR, 0xC8C8C8),
                Map.entry(TokenKind.KEYWORD, 0x569CD6),
                Map.entry(TokenKind.TYPE, 0x4EC9B0),
                Map.entry(TokenKind.PATH, 0x4FC1FF),
                Map.entry(TokenKind.PLAIN, 0xD4D4D4)));
    }

    @Override
    public SurfaceStyle createSurface() {
        return new SurfaceStyle(0x1E1E1E, 0xD4D4D4, 0x264F78, 0xFFFFFF, 0xF48771, 0x808080);
    }

    @Override
    public PromptStyle createPrompt() {
        return new PromptStyle(0x4EC9B0, 0x569CD6);
    }
}
