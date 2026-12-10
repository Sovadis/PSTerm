package ua.kpi.trpz.psterm.client.interpreter;

/** Вираз граматики службових команд; виконується над контекстом інтерфейсу. */
public interface UiExpression {

    /** Виконує команду в контексті. */
    void interpret(UiContext ctx);
}
