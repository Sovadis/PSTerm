package ua.kpi.trpz.psterm.client.interpreter;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import ua.kpi.trpz.psterm.client.model.ProfileSettings;
import ua.kpi.trpz.psterm.client.theme.ThemeRegistry;

/**
 * Парсер службових команд методом рекурсивного спуску.
 * Граматика: {@code рядок := команда (';' команда)* [';']}, {@code команда := ':' назва аргумент*},
 * аргумент — слово або текст у лапках. Нова команда — один виклик {@code rule} у реєстрі {@link #RULES}.
 */
public final class UiCommandParser {

    /** Будує вираз команди з її аргументів. */
    @FunctionalInterface
    private interface ExpressionBuilder {
        UiExpression build(Arguments args) throws ParseException;
    }

    private record Rule(String usage, String description, ExpressionBuilder builder) {
    }

    private static final Map<String, Rule> RULES = new LinkedHashMap<>();

    static {
        rule("theme", "<" + String.join("|", ThemeRegistry.ids()) + ">", "змінити тему",
                a -> new ThemeExpression(a.theme()));
        rule("color", "<вид> <#RRGGBB>", "колір виду конструкції (COMMAND, PARAMETER, ...)",
                a -> new ColorExpression(a.kind(), a.color()));
        rule("background", "<#RRGGBB>", "колір фону", a -> new BackgroundExpression(a.color()));
        rule("font", "<розмір>", "розмір шрифту " + ProfileSettings.MIN_FONT_SIZE + "–" + ProfileSettings.MAX_FONT_SIZE,
                a -> new FontExpression(a.integer("розмір шрифту", ProfileSettings.MIN_FONT_SIZE, ProfileSettings.MAX_FONT_SIZE)));
        rule("size", "<ширина> <висота>", "розмір вікна",
                a -> new SizeExpression(
                        a.integer("ширина вікна", ProfileSettings.MIN_WINDOW_WIDTH, ProfileSettings.MAX_WINDOW_WIDTH),
                        a.integer("висота вікна", ProfileSettings.MIN_WINDOW_HEIGHT, ProfileSettings.MAX_WINDOW_HEIGHT)));
        rule("new", "", "нова вкладка", a -> new NewTabExpression());
        rule("split", "h|v", "розділити панель (h — одна під одною, v — поруч)",
                a -> new SplitExpression(a.horizontal()));
        rule("close", "", "закрити панель", a -> new CloseExpression());
        rule("clear", "", "очистити вивід", a -> new ClearExpression());
        rule("history", "", "історія команд", a -> new HistoryExpression());
        rule("help", "", "ця довідка", a -> new HelpExpression(helpLines()));
    }

    private UiCommandParser() {
    }

    /** Розбирає рядок службових команд (наприклад {@code :theme dark; :font 16}) у вираз. */
    public static UiExpression parse(String line) throws ParseException {
        LineCursor cursor = new LineCursor(line);
        List<UiExpression> statements = new ArrayList<>();
        do {
            statements.add(parseStatement(cursor));
        } while (cursor.consumeSeparator());
        return statements.size() == 1 ? statements.get(0) : new SequenceExpression(statements);
    }

    private static UiExpression parseStatement(LineCursor cursor) throws ParseException {
        cursor.expectColon();
        int nameStart = cursor.position() - 1;
        String name = cursor.readName();
        if (name.isEmpty()) {
            throw new ParseException("Після ':' очікується назва команди", cursor.position());
        }
        Rule rule = RULES.get(name.toLowerCase(Locale.ROOT));
        if (rule == null) {
            throw new ParseException("Невідома команда ':" + name + "'. Доступні: :"
                    + String.join(", :", RULES.keySet()), nameStart);
        }
        Arguments args = cursor.readArguments();
        UiExpression expression = rule.builder().build(args);
        args.finish();
        return expression;
    }

    private static void rule(String name, String usage, String description, ExpressionBuilder builder) {
        RULES.put(name, new Rule(usage, description, builder));
    }

    private static List<String> helpLines() {
        List<String> lines = new ArrayList<>();
        RULES.forEach((name, rule) -> lines.add(
                ":" + name + (rule.usage().isEmpty() ? "" : " " + rule.usage()) + " — " + rule.description()));
        lines.add("Кілька команд розділяються символом ';', наприклад :theme dark; :font 16");
        return lines;
    }
}
