package ua.kpi.trpz.psterm.client.interpreter;

/** Помилка розбору службової команди з позицією (індекс символу від 0) у рядку. */
public final class ParseException extends Exception {

    private final int position;

    public ParseException(String message, int position) {
        super(message + " (символ " + (position + 1) + ")");
        this.position = position;
    }

    /** Індекс символу в рядку, на якому виявлено помилку (від 0). */
    public int position() {
        return position;
    }
}
