package ua.kpi.trpz.psterm.client.interpreter;

import java.util.List;

/** {@code :help} — надрукувати довідку; рядки формуються парсером із реєстру команд. */
public record HelpExpression(List<String> lines) implements UiExpression {

    public HelpExpression {
        lines = List.copyOf(lines);
    }

    @Override
    public void interpret(UiContext ctx) {
        ctx.print(String.join("\n", lines));
    }
}
