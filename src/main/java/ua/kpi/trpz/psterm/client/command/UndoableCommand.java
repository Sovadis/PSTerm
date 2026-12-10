package ua.kpi.trpz.psterm.client.command;

/** Команда зміни налаштувань, яку можна виконати, скасувати та повторити. */
public interface UndoableCommand {

    /** Виконує (або повторює) зміну. */
    void execute();

    /** Повертає стан, що був до {@link #execute()}. */
    void undo();

    /** Короткий опис зміни для користувача. */
    String description();
}
