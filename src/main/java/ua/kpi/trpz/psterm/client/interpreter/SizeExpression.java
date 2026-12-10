package ua.kpi.trpz.psterm.client.interpreter;

/** {@code :size <ширина> <висота>} — розмір вікна. */
public record SizeExpression(int width, int height) implements UiExpression {

    @Override
    public void interpret(UiContext ctx) {
        ctx.setWindowSize(width, height);
    }
}
