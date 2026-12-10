package ua.kpi.trpz.psterm.client.interpreter;

import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import ua.kpi.trpz.psterm.client.highlight.TokenKind;
import ua.kpi.trpz.psterm.client.theme.ThemeRegistry;

/** Аргументи однієї службової команди з типізованим читанням і перевіркою. */
final class Arguments {

    /** Слово аргументу та його позиція в рядку. */
    record Word(String text, int position) {
    }

    private final List<Word> words;
    private final int endPosition;
    private int next;

    Arguments(List<Word> words, int endPosition) {
        this.words = words;
        this.endPosition = endPosition;
    }

    /** Ідентифікатор відомої теми (регістр не враховується). */
    String theme() throws ParseException {
        Word word = take("назва теми");
        String id = word.text().toLowerCase(Locale.ROOT);
        if (!ThemeRegistry.ids().contains(id)) {
            throw new ParseException("Невідома тема '" + word.text() + "'. Доступні: "
                    + String.join(", ", ThemeRegistry.ids()), word.position());
        }
        return id;
    }

    /** Вид лексем (регістр не враховується). */
    TokenKind kind() throws ParseException {
        Word word = take("вид конструкції");
        try {
            return TokenKind.valueOf(word.text().toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException e) {
            throw new ParseException("Невідомий вид конструкції '" + word.text() + "'. Доступні: "
                    + String.join(", ", Arrays.stream(TokenKind.values()).map(Enum::name).toList()), word.position());
        }
    }

    /** Колір у форматі #RRGGBB або #RGB. */
    int color() throws ParseException {
        Word word = take("колір #RRGGBB");
        String text = word.text();
        boolean valid = text.matches("#[0-9a-fA-F]{6}|#[0-9a-fA-F]{3}");
        if (!valid) {
            throw new ParseException("Очікується колір #RRGGBB або #RGB, отримано '" + text + "'", word.position());
        }
        String hex = text.substring(1);
        if (hex.length() == 3) {
            hex = "" + hex.charAt(0) + hex.charAt(0) + hex.charAt(1) + hex.charAt(1) + hex.charAt(2) + hex.charAt(2);
        }
        return Integer.parseInt(hex, 16);
    }

    /** Ціле число в межах [min; max]; {@code what} — назва величини для повідомлення. */
    int integer(String what, int min, int max) throws ParseException {
        Word word = take(what);
        if (word.text().matches("[+-]?\\d{1,9}")) {
            int value = Integer.parseInt(word.text());
            if (value >= min && value <= max) {
                return value;
            }
        }
        throw new ParseException("Очікується ціле число від " + min + " до " + max + " (" + what
                + "), отримано '" + word.text() + "'", word.position());
    }

    /** Напрям розділення: {@code true} для 'h', {@code false} для 'v'. */
    boolean horizontal() throws ParseException {
        Word word = take("напрям розділення h або v");
        return switch (word.text().toLowerCase(Locale.ROOT)) {
            case "h" -> true;
            case "v" -> false;
            default -> throw new ParseException("Очікується h або v, отримано '" + word.text() + "'", word.position());
        };
    }

    /** Перевіряє, що всі аргументи прочитано. */
    void finish() throws ParseException {
        if (next < words.size()) {
            Word extra = words.get(next);
            throw new ParseException("Зайвий аргумент '" + extra.text() + "'", extra.position());
        }
    }

    private Word take(String what) throws ParseException {
        if (next >= words.size()) {
            throw new ParseException("Бракує аргументу: " + what, endPosition);
        }
        return words.get(next++);
    }
}
