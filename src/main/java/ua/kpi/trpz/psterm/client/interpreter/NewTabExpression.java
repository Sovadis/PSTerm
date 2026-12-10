package ua.kpi.trpz.psterm.client.interpreter;

/** {@code :new} — нова вкладка. */
public record NewTabExpression() implements UiExpression {

    @Override
    public void interpret(UiContext ctx) {
        ctx.newTab();
    }
}
