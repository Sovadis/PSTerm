package ua.kpi.trpz.psterm.client.interpreter;

import java.util.List;

/** Послідовність команд, розділених «;»; виконується по порядку до першої помилки. */
public record SequenceExpression(List<UiExpression> expressions) implements UiExpression {

    public SequenceExpression {
        expressions = List.copyOf(expressions);
    }

    @Override
    public void interpret(UiContext ctx) {
        expressions.forEach(expression -> expression.interpret(ctx));
    }
}
