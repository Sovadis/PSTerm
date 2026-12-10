package ua.kpi.trpz.psterm.client.theme;

import java.util.Map;
import ua.kpi.trpz.psterm.client.highlight.TokenKind;

/** Контрастна тема: яскравий текст на чорному фоні. */
public final class HighContrastThemeFactory implements ThemeFactory {

    @Override
    public String id() {
        return "contrast";
    }

    @Override
    public String displayName() {
        return "Висока контрастність";
    }

    @Override
    public SyntaxPalette createPalette() {
        return new SyntaxPalette(Map.ofEntries(
                Map.entry(TokenKind.COMMAND, 0xFFFF00),
                Map.entry(TokenKind.PARAMETER, 0xFF80FF),
                Map.entry(TokenKind.VARIABLE, 0x00FFFF),
                Map.entry(TokenKind.STRING, 0xFFA500),
                Map.entry(TokenKind.NUMBER, 0x90EE90),
                Map.entry(TokenKind.COMMENT, 0x8FBC8F),
                Map.entry(TokenKind.OPERATOR, 0xFFFFFF),
                Map.entry(TokenKind.KEYWORD, 0x569CFF),
                Map.entry(TokenKind.TYPE, 0x00FF7F),
                Map.entry(TokenKind.PATH, 0x40E0D0),
                Map.entry(TokenKind.PLAIN, 0xFFFFFF)));
    }

    @Override
    public SurfaceStyle createSurface() {
        return new SurfaceStyle(0x000000, 0xFFFFFF, 0x0050A0, 0xFFFFFF, 0xFF5555, 0xC0C0C0);
    }

    @Override
    public PromptStyle createPrompt() {
        return new PromptStyle(0x00FF00, 0x00FFFF);
    }
}
