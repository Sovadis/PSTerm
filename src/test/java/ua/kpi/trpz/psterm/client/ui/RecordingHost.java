package ua.kpi.trpz.psterm.client.ui;

import java.util.ArrayList;
import java.util.List;
import ua.kpi.trpz.psterm.client.interpreter.UiContext;

/** Вікно-заглушка для тестів панелей: запам'ятовує сповіщення. */
final class RecordingHost implements PaneHost {

    final RecordingUiContext ui = new RecordingUiContext();
    final List<String> events = new ArrayList<>();

    @Override
    public UiContext uiContext() {
        return ui;
    }

    @Override
    public void paneFocused(TerminalPanel panel) {
        events.add("focused");
    }

    @Override
    public void paneChanged(TerminalPanel panel) {
        events.add("changed");
    }

    @Override
    public void layoutChanged() {
        events.add("layout");
    }

    @Override
    public void tabsEmpty() {
        events.add("empty");
    }

    @Override
    public void reportError(String message) {
        events.add("error " + message);
    }
}
