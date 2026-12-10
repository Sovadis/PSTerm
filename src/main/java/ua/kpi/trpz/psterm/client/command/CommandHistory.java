package ua.kpi.trpz.psterm.client.command;

import java.util.ArrayDeque;
import java.util.Deque;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;

/** Історія виконаних команд зі скасуванням і повтором (обмежена {@value #LIMIT} записами); для потоку UI. */
public final class CommandHistory {

    public static final int LIMIT = 100;

    private final Deque<UndoableCommand> undoStack = new ArrayDeque<>();
    private final Deque<UndoableCommand> redoStack = new ArrayDeque<>();
    private final List<Runnable> listeners = new CopyOnWriteArrayList<>();

    /** Виконує команду й запам'ятовує її; стек повторів очищується. */
    public void execute(UndoableCommand command) {
        command.execute();
        undoStack.push(command);
        if (undoStack.size() > LIMIT) {
            undoStack.removeLast();
        }
        redoStack.clear();
        fireChanged();
    }

    /** Скасовує останню команду; {@code false}, якщо скасовувати нічого. */
    public boolean undo() {
        if (undoStack.isEmpty()) {
            return false;
        }
        UndoableCommand command = undoStack.pop();
        command.undo();
        redoStack.push(command);
        fireChanged();
        return true;
    }

    /** Повторює останню скасовану команду; {@code false}, якщо повторювати нічого. */
    public boolean redo() {
        if (redoStack.isEmpty()) {
            return false;
        }
        UndoableCommand command = redoStack.pop();
        command.execute();
        undoStack.push(command);
        fireChanged();
        return true;
    }

    public boolean canUndo() {
        return !undoStack.isEmpty();
    }

    public boolean canRedo() {
        return !redoStack.isEmpty();
    }

    /** Реєструє слухача, якого викликають після кожної зміни стеків. */
    public void addChangeListener(Runnable listener) {
        listeners.add(listener);
    }

    private void fireChanged() {
        listeners.forEach(Runnable::run);
    }
}
