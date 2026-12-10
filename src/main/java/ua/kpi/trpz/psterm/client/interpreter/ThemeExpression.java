package ua.kpi.trpz.psterm.client.interpreter;

/** {@code :theme <id>} — застосувати тему. */
public record ThemeExpression(String themeId) implements UiExpression {

    @Override
    public void interpret(UiContext ctx) {
        ctx.applyTheme(themeId);
    }
}
