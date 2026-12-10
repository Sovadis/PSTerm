package ua.kpi.trpz.psterm.client.ui;

import java.util.ArrayList;
import java.util.List;
import ua.kpi.trpz.psterm.client.highlight.TokenKind;
import ua.kpi.trpz.psterm.client.interpreter.UiContext;

/** Контекст службових команд для тестів: запам'ятовує виклики текстом. */
final class RecordingUiContext implements UiContext {

    final List<String> calls = new ArrayList<>();

    @Override
    public void applyTheme(String id) {
        calls.add("theme " + id);
    }

    @Override
    public void setTokenColor(TokenKind kind, int rgb) {
        calls.add("color " + kind);
    }

    @Override
    public void setBackground(int rgb) {
        calls.add("background");
    }

    @Override
    public void setFontSize(int size) {
        calls.add("font " + size);
    }

    @Override
    public void setWindowSize(int width, int height) {
        calls.add("size");
    }

    @Override
    public void newTab() {
        calls.add("new");
    }

    @Override
    public void split(boolean horizontal) {
        calls.add("split " + (horizontal ? "h" : "v"));
    }

    @Override
    public void closePane() {
        calls.add("close");
    }

    @Override
    public void clearOutput() {
        calls.add("clear");
    }

    @Override
    public void showHistory() {
        calls.add("history");
    }

    @Override
    public void showHelp() {
        calls.add("help");
    }

    @Override
    public void print(String text) {
        calls.add("print " + text);
    }
}
