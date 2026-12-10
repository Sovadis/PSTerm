package ua.kpi.trpz.psterm.client.ui;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.Test;

class InputHistoryTest {

    private static InputHistory of(String... lines) {
        InputHistory history = new InputHistory();
        history.addAll(List.of(lines));
        return history;
    }

    @Test
    void upWalksBackFromTheNewestEntry() {
        InputHistory history = of("one", "two", "three");

        assertEquals(Optional.of("three"), history.previous(""));
        assertEquals(Optional.of("two"), history.previous("three"));
        assertEquals(Optional.of("one"), history.previous("two"));
    }

    @Test
    void upStopsAtTheOldestEntry() {
        InputHistory history = of("one", "two");
        history.previous("");
        history.previous("");

        assertTrue(history.previous("one").isEmpty());
    }

    @Test
    void downReturnsTheDraftAfterTheNewestEntry() {
        InputHistory history = of("one", "two");
        history.previous("draft text");
        history.previous("two");

        assertEquals(Optional.of("two"), history.next());
        assertEquals(Optional.of("draft text"), history.next());
        assertTrue(history.next().isEmpty());
    }

    @Test
    void downWithoutNavigationDoesNothing() {
        assertTrue(of("one").next().isEmpty());
    }

    @Test
    void blankLinesAndImmediateRepeatsAreNotStored() {
        InputHistory history = of("one", "  ", "one", "two", "one");

        assertEquals(List.of("one", "two", "one"), history.entries());
    }

    @Test
    void addingALineResetsNavigation() {
        InputHistory history = of("one", "two");
        history.previous("");
        history.add("three");

        assertEquals(Optional.of("three"), history.previous(""));
    }

    @Test
    void historyIsLimited() {
        InputHistory history = new InputHistory();
        for (int i = 0; i < InputHistory.LIMIT + 10; i++) {
            history.add("cmd " + i);
        }

        assertEquals(InputHistory.LIMIT, history.entries().size());
        assertEquals("cmd 10", history.entries().get(0));
    }

    @Test
    void emptyHistoryHasNothingToShow() {
        assertTrue(new InputHistory().previous("x").isEmpty());
    }
}
