package ua.kpi.trpz.psterm.client.interpreter;

import ua.kpi.trpz.psterm.client.highlight.TokenKind;

/** {@code :color <вид> <#RRGGBB>} — колір виду лексем. */
public record ColorExpression(TokenKind kind, int rgb) implements UiExpression {

    @Override
    public void interpret(UiContext ctx) {
        ctx.setTokenColor(kind, rgb);
    }
}
