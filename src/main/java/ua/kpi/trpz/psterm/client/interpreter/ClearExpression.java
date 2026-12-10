package ua.kpi.trpz.psterm.client.interpreter;

/** {@code :clear} — очистити вивід. */
public record ClearExpression() implements UiExpression {

    @Override
    public void interpret(UiContext ctx) {
        ctx.clearOutput();
    }
}
