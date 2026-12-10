package ua.kpi.trpz.psterm.client.theme;

import java.util.Collections;
import java.util.EnumMap;
import java.util.Map;
import ua.kpi.trpz.psterm.client.highlight.TokenKind;

/** Незмінна палітра кольорів (RGB) для всіх видів лексем. */
public record SyntaxPalette(Map<TokenKind, Integer> rgb) {

    public SyntaxPalette {
        EnumMap<TokenKind, Integer> copy = new EnumMap<>(TokenKind.class);
        copy.putAll(rgb);
        for (TokenKind kind : TokenKind.values()) {
            if (!copy.containsKey(kind)) {
                throw new IllegalArgumentException("У палітрі немає кольору для " + kind);
            }
        }
        rgb = Collections.unmodifiableMap(copy);
    }

    /** Колір заданого виду лексем. */
    public int colorOf(TokenKind kind) {
        return rgb.get(kind);
    }

    /** Нова палітра, у якій змінено колір одного виду. */
    public SyntaxPalette with(TokenKind kind, int color) {
        EnumMap<TokenKind, Integer> copy = new EnumMap<>(rgb);
        copy.put(kind, color);
        return new SyntaxPalette(copy);
    }
}
