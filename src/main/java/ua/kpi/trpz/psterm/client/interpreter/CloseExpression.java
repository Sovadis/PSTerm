package ua.kpi.trpz.psterm.client.interpreter;

/** {@code :close} — закрити панель. */
public record CloseExpression() implements UiExpression {

    @Override
    public void interpret(UiContext ctx) {
        ctx.closePane();
    }
}
