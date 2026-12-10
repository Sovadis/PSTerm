package ua.kpi.trpz.psterm.client.interpreter;

/** {@code :background <#RRGGBB>} — колір фону. */
public record BackgroundExpression(int rgb) implements UiExpression {

    @Override
    public void interpret(UiContext ctx) {
        ctx.setBackground(rgb);
    }
}
