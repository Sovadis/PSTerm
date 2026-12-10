package ua.kpi.trpz.psterm.client.interpreter;

import java.util.ArrayList;
import java.util.List;
import ua.kpi.trpz.psterm.client.highlight.TokenKind;

/** Фейковий контекст: записує виклики у вигляді рядків. */
class FakeUiContext implements UiContext {

    final List<String> calls = new ArrayList<>();

    @Override
    public void applyTheme(String id) {
        calls.add("theme " + id);
    }

    @Override
    public void setTokenColor(TokenKind kind, int rgb) {
        calls.add("color " + kind + " " + String.format("%06X", rgb));
    }

    @Override
    public void setBackground(int rgb) {
        calls.add("background " + String.format("%06X", rgb));
    }

    @Override
    public void setFontSize(int size) {
        calls.add("font " + size);
    }

    @Override
    public void setWindowSize(int width, int height) {
        calls.add("size " + width + "x" + height);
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
