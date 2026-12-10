package ua.kpi.trpz.psterm.client.interpreter;

/** {@code :font <розмір>} — розмір шрифту. */
public record FontExpression(int size) implements UiExpression {

    @Override
    public void interpret(UiContext ctx) {
        ctx.setFontSize(size);
    }
}
