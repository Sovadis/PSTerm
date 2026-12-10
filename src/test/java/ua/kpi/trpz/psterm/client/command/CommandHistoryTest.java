package ua.kpi.trpz.psterm.client.command;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class CommandHistoryTest {

    private static final class Counter {
        int value;
    }

    private static UndoableCommand add(Counter counter, int delta) {
        return new UndoableCommand() {
            @Override
            public void execute() {
                counter.value += delta;
            }

            @Override
            public void undo() {
                counter.value -= delta;
            }

            @Override
            public String description() {
                return "+" + delta;
            }
        };
    }

    private CommandHistory history;
    private Counter counter;

    @BeforeEach
    void setUp() {
        history = new CommandHistory();
        counter = new Counter();
    }

    @Test
    void startsEmpty() {
        assertFalse(history.canUndo());
        assertFalse(history.canRedo());
        assertFalse(history.undo());
        assertFalse(history.redo());
    }

    @Test
    void executeRunsCommandAndEnablesUndo() {
        history.execute(add(counter, 5));
        assertEquals(5, counter.value);
        assertTrue(history.canUndo());
        assertFalse(history.canRedo());
    }

    @Test
    void undoAndRedoWalkTheStack() {
        history.execute(add(counter, 1));
        history.execute(add(counter, 10));
        assertTrue(history.undo());
        assertEquals(1, counter.value);
        assertTrue(history.canRedo());
        assertTrue(history.undo());
        assertEquals(0, counter.value);
        assertFalse(history.canUndo());
        assertTrue(history.redo());
        assertTrue(history.redo());
        assertEquals(11, counter.value);
        assertFalse(history.canRedo());
    }

    @Test
    void newCommandClearsRedoStack() {
        history.execute(add(counter, 1));
        history.undo();
        history.execute(add(counter, 2));
        assertFalse(history.canRedo());
        assertEquals(2, counter.value);
    }

    @Test
    void keepsOnlyLastHundredCommands() {
        for (int i = 0; i < CommandHistory.LIMIT + 20; i++) {
            history.execute(add(counter, 1));
        }
        int undone = 0;
        while (history.undo()) {
            undone++;
        }
        assertEquals(CommandHistory.LIMIT, undone);
        assertEquals(20, counter.value);
    }

    @Test
    void failedCommandIsNotRecorded() {
        UndoableCommand failing = new UndoableCommand() {
            @Override
            public void execute() {
                throw new IllegalStateException("збій");
            }

            @Override
            public void undo() {
            }

            @Override
            public String description() {
                return "збій";
            }
        };
        assertThrows(IllegalStateException.class, () -> history.execute(failing));
        assertFalse(history.canUndo());
    }

    @Test
    void listenersAreNotifiedOnEveryChange() {
        List<String> events = new ArrayList<>();
        history.addChangeListener(() -> events.add(history.canUndo() + "/" + history.canRedo()));
        history.execute(add(counter, 1));
        history.undo();
        history.redo();
        history.undo();
        assertEquals(List.of("true/false", "false/true", "true/false", "false/true"), events);
    }

    @Test
    void emptyUndoDoesNotNotify() {
        List<Integer> events = new ArrayList<>();
        history.addChangeListener(() -> events.add(1));
        history.undo();
        history.redo();
        assertTrue(events.isEmpty());
    }
}
