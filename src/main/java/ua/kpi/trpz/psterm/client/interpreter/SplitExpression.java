package ua.kpi.trpz.psterm.client.interpreter;

/** {@code :split h|v} — розділити панель. */
public record SplitExpression(boolean horizontal) implements UiExpression {

    @Override
    public void interpret(UiContext ctx) {
        ctx.split(horizontal);
    }
}
