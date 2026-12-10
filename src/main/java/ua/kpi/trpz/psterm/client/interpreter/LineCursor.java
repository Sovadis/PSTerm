package ua.kpi.trpz.psterm.client.interpreter;

import java.util.ArrayList;
import java.util.List;

/** Курсор по рядку службових команд: читає назви команд і слова аргументів. */
final class LineCursor {

    private final String text;
    private int pos;

    LineCursor(String text) {
        this.text = text;
    }

    int position() {
        return pos;
    }

    boolean atEnd() {
        return pos >= text.length();
    }

    void skipSpaces() {
        while (!atEnd() && Character.isWhitespace(text.charAt(pos))) {
            pos++;
        }
    }

    /** Споживає ';' між командами; {@code true}, якщо після нього є ще команда. */
    boolean consumeSeparator() {
        skipSpaces();
        if (atEnd() || text.charAt(pos) != ';') {
            return false;
        }
        pos++;
        skipSpaces();
        return !atEnd();
    }

    /** Споживає ':' на початку команди. */
    void expectColon() throws ParseException {
        skipSpaces();
        if (atEnd() || text.charAt(pos) != ':') {
            throw new ParseException("Службова команда має починатися з ':'", pos);
        }
        pos++;
    }

    /** Читає назву команди (літери, цифри, '-', '_'); може бути порожньою. */
    String readName() {
        int start = pos;
        while (!atEnd() && (Character.isLetterOrDigit(text.charAt(pos)) || "-_".indexOf(text.charAt(pos)) >= 0)) {
            pos++;
        }
        return text.substring(start, pos);
    }

    /** Читає слова аргументів до ';' або кінця рядка; слово може бути в лапках. */
    Arguments readArguments() throws ParseException {
        List<Arguments.Word> words = new ArrayList<>();
        while (true) {
            skipSpaces();
            if (atEnd() || text.charAt(pos) == ';') {
                return new Arguments(words, pos);
            }
            words.add(readWord());
        }
    }

    private Arguments.Word readWord() throws ParseException {
        int start = pos;
        char first = text.charAt(pos);
        if (first == '"' || first == '\'') {
            int close = text.indexOf(first, pos + 1);
            if (close < 0) {
                throw new ParseException("Не закрито лапки", start);
            }
            pos = close + 1;
            if (!atEnd() && !Character.isWhitespace(text.charAt(pos)) && text.charAt(pos) != ';') {
                throw new ParseException("Після закритих лапок очікується пробіл або ';'", pos);
            }
            return new Arguments.Word(text.substring(start + 1, close), start);
        }
        while (!atEnd() && !Character.isWhitespace(text.charAt(pos)) && text.charAt(pos) != ';') {
            pos++;
        }
        return new Arguments.Word(text.substring(start, pos), start);
    }
}
