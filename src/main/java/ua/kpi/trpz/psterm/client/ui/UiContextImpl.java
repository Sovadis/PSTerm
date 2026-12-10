package ua.kpi.trpz.psterm.client.ui;

import ua.kpi.trpz.psterm.client.command.ApplyThemeCommand;
import ua.kpi.trpz.psterm.client.command.CommandHistory;
import ua.kpi.trpz.psterm.client.command.SetBackgroundCommand;
import ua.kpi.trpz.psterm.client.command.SetFontCommand;
import ua.kpi.trpz.psterm.client.command.SetTokenColorCommand;
import ua.kpi.trpz.psterm.client.command.SetWindowSizeCommand;
import ua.kpi.trpz.psterm.client.highlight.TokenKind;
import ua.kpi.trpz.psterm.client.interpreter.ParseException;
import ua.kpi.trpz.psterm.client.interpreter.UiCommandParser;
import ua.kpi.trpz.psterm.client.interpreter.UiContext;
import ua.kpi.trpz.psterm.client.model.ProfileSettings;
import ua.kpi.trpz.psterm.client.theme.ThemeRegistry;

/** Виконує службові команди {@code :…} над налаштуваннями (через {@link CommandHistory}) та активною панеллю. */
final class UiContextImpl implements UiContext {

    private final ProfileSettings settings;
    private final CommandHistory history;
    private final TerminalTabs tabs;

    UiContextImpl(ProfileSettings settings, CommandHistory history, TerminalTabs tabs) {
        this.settings = settings;
        this.history = history;
        this.tabs = tabs;
    }

    @Override
    public void applyTheme(String id) {
        history.execute(new ApplyThemeCommand(settings, ThemeRegistry.get(id)));
    }

    @Override
    public void setTokenColor(TokenKind kind, int rgb) {
        history.execute(new SetTokenColorCommand(settings, kind, rgb));
    }

    @Override
    public void setBackground(int rgb) {
        history.execute(new SetBackgroundCommand(settings, rgb));
    }

    @Override
    public void setFontSize(int size) {
        history.execute(new SetFontCommand(settings, settings.getFontFamily(), size));
    }

    @Override
    public void setWindowSize(int width, int height) {
        history.execute(new SetWindowSizeCommand(settings, width, height));
    }

    @Override
    public void newTab() {
        tabs.newTab();
    }

    @Override
    public void split(boolean horizontal) {
        tabs.splitActive(horizontal);
    }

    @Override
    public void closePane() {
        tabs.closeActive();
    }

    @Override
    public void clearOutput() {
        TerminalPanel panel = tabs.activePanel();
        if (panel != null) {
            panel.clearOutput();
        }
    }

    @Override
    public void showHistory() {
        TerminalPanel panel = tabs.activePanel();
        if (panel != null) {
            panel.showHistory();
        }
    }

    @Override
    public void showHelp() {
        try {
            UiCommandParser.parse(":help").interpret(this);
        } catch (ParseException e) {
            throw new IllegalStateException(e);
        }
    }

    @Override
    public void print(String text) {
        TerminalPanel panel = tabs.activePanel();
        if (panel != null) {
            panel.printInfo(text);
        }
    }
}
