package ua.kpi.trpz.psterm.client.interpreter;

/** {@code :history} — показати історію команд. */
public record HistoryExpression() implements UiExpression {

    @Override
    public void interpret(UiContext ctx) {
        ctx.showHistory();
    }
}
