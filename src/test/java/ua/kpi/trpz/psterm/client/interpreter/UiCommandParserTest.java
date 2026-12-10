package ua.kpi.trpz.psterm.client.interpreter;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.params.provider.Arguments.arguments;

import java.util.List;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;
import org.junit.jupiter.params.provider.ValueSource;
import ua.kpi.trpz.psterm.client.highlight.TokenKind;

class UiCommandParserTest {

    private static List<String> run(String line) throws ParseException {
        FakeUiContext ctx = new FakeUiContext();
        UiCommandParser.parse(line).interpret(ctx);
        return ctx.calls;
    }

    static Stream<Arguments> validCommands() {
        return Stream.of(
                arguments(":theme dark", "theme dark"),
                arguments(":theme SOLARIZED", "theme solarized"),
                arguments(":theme \"contrast\"", "theme contrast"),
                arguments(":color command #ff0000", "color COMMAND FF0000"),
                arguments(":color String #A31515", "color STRING A31515"),
                arguments(":color PATH #0f8", "color PATH 00FF88"),
                arguments(":color plain #000", "color PLAIN 000000"),
                arguments(":background #FDF6E3", "background FDF6E3"),
                arguments(":background #fff", "background FFFFFF"),
                arguments(":font 16", "font 16"),
                arguments(":font 8", "font 8"),
                arguments(":font 48", "font 48"),
                arguments(":size 1200 800", "size 1200x800"),
                arguments(":size 400 300", "size 400x300"),
                arguments(":size 7680 4320", "size 7680x4320"),
                arguments(":new", "new"),
                arguments(":split h", "split h"),
                arguments(":split V", "split v"),
                arguments(":close", "close"),
                arguments(":clear", "clear"),
                arguments(":history", "history"),
                arguments("   :new   ", "new"),
                arguments(":NEW", "new"),
                arguments(":font   '20'", "font 20"));
    }

    @ParameterizedTest(name = "{0}")
    @MethodSource("validCommands")
    void parsesAndInterpretsCommand(String line, String expectedCall) throws ParseException {
        assertEquals(List.of(expectedCall), run(line));
    }

    @Test
    void sequenceRunsCommandsInOrder() throws ParseException {
        assertEquals(List.of("theme solarized", "font 16"), run(":theme solarized; :font 16"));
    }

    @Test
    void sequenceToleratesSpacesAndTrailingSemicolon() throws ParseException {
        assertEquals(List.of("new", "split v", "clear"), run(":new ;:split v;   :clear ;"));
    }

    @Test
    void singleCommandIsNotWrappedInSequence() throws ParseException {
        assertInstanceOf(FontExpression.class, UiCommandParser.parse(":font 12"));
        assertInstanceOf(SequenceExpression.class, UiCommandParser.parse(":font 12; :new"));
    }

    @Test
    void parserBuildsExpectedExpressionTypes() throws ParseException {
        assertEquals(new ThemeExpression("dark"), UiCommandParser.parse(":theme dark"));
        assertEquals(new ColorExpression(TokenKind.KEYWORD, 0x0000FF), UiCommandParser.parse(":color keyword #00f"));
        assertEquals(new BackgroundExpression(0x123456), UiCommandParser.parse(":background #123456"));
        assertEquals(new SizeExpression(800, 600), UiCommandParser.parse(":size 800 600"));
        assertEquals(new SplitExpression(true), UiCommandParser.parse(":split h"));
        assertEquals(new NewTabExpression(), UiCommandParser.parse(":new"));
        assertEquals(new CloseExpression(), UiCommandParser.parse(":close"));
        assertEquals(new ClearExpression(), UiCommandParser.parse(":clear"));
        assertEquals(new HistoryExpression(), UiCommandParser.parse(":history"));
    }

    @Test
    void semicolonInsideQuotesBelongsToTheArgument() {
        ParseException e = assertThrows(ParseException.class, () -> UiCommandParser.parse(":theme \"a;b\""));
        assertTrue(e.getMessage().contains("Невідома тема 'a;b'"), e.getMessage());
    }

    @Test
    void helpListsEveryRegisteredCommand() throws ParseException {
        List<String> calls = run(":help");
        assertEquals(1, calls.size());
        String text = calls.get(0);
        for (String name : List.of("theme", "color", "background", "font", "size", "new", "split", "close", "clear",
                "history", "help")) {
            assertTrue(text.contains(":" + name), "у довідці немає :" + name);
        }
        assertTrue(text.contains("light|dark|solarized|contrast"));
    }

    static Stream<Arguments> invalidCommands() {
        return Stream.of(
                arguments("", "починатися з ':'", 0),
                arguments("theme dark", "починатися з ':'", 0),
                arguments(":", "назва команди", 1),
                arguments(":unknown", "Невідома команда ':unknown'", 0),
                arguments(":new; foo", "починатися з ':'", 6),
                arguments(":new;; :new", "починатися з ':'", 5),
                arguments(":theme", "Бракує аргументу: назва теми", 6),
                arguments(":theme neon", "Невідома тема 'neon'. Доступні: light, dark, solarized, contrast", 7),
                arguments(":color", "Бракує аргументу: вид конструкції", 6),
                arguments(":color foo #fff", "Невідомий вид конструкції 'foo'. Доступні: COMMAND", 7),
                arguments(":color command", "Бракує аргументу: колір #RRGGBB", 14),
                arguments(":color command red", "Очікується колір #RRGGBB або #RGB, отримано 'red'", 15),
                arguments(":color command #12345", "Очікується колір", 15),
                arguments(":color command ff0000", "Очікується колір", 15),
                arguments(":color command #gg0000", "Очікується колір", 15),
                arguments(":background", "Бракує аргументу", 11),
                arguments(":font", "Бракує аргументу: розмір шрифту", 5),
                arguments(":font 7", "Очікується ціле число від 8 до 48 (розмір шрифту), отримано '7'", 6),
                arguments(":font 49", "від 8 до 48", 6),
                arguments(":font big", "отримано 'big'", 6),
                arguments(":font 1.5", "отримано '1.5'", 6),
                arguments(":font 99999999999", "від 8 до 48", 6),
                arguments(":size 800", "Бракує аргументу: висота вікна", 9),
                arguments(":size 399 600", "від 400 до 7680 (ширина вікна)", 6),
                arguments(":size 800 299", "від 300 до 4320 (висота вікна)", 10),
                arguments(":size 800 4321", "від 300 до 4320", 10),
                arguments(":split", "Бракує аргументу: напрям розділення h або v", 6),
                arguments(":split x", "Очікується h або v, отримано 'x'", 7),
                arguments(":new now", "Зайвий аргумент 'now'", 5),
                arguments(":font 12 14", "Зайвий аргумент '14'", 9),
                arguments(":theme \"dark", "Не закрито лапки", 7),
                arguments(":theme \"dark\"x", "Після закритих лапок", 13));
    }

    @ParameterizedTest(name = "[{index}] {0}")
    @MethodSource("invalidCommands")
    void reportsErrorInUkrainianWithPosition(String line, String messagePart, int position) {
        ParseException e = assertThrows(ParseException.class, () -> UiCommandParser.parse(line));
        assertTrue(e.getMessage().contains(messagePart), e.getMessage());
        assertEquals(position, e.position());
        assertTrue(e.getMessage().endsWith("(символ " + (position + 1) + ")"), e.getMessage());
    }

    @ParameterizedTest
    @ValueSource(strings = {":theme dark; :bogus", ":new; :font 1", ":font 12; :theme neon"})
    void errorInLaterCommandRejectsWholeLineBeforeExecution(String line) {
        assertThrows(ParseException.class, () -> UiCommandParser.parse(line));
    }

    @Test
    void errorMessageForUnknownCommandListsAvailableOnes() {
        ParseException e = assertThrows(ParseException.class, () -> UiCommandParser.parse(":wat"));
        assertTrue(e.getMessage().contains(":theme, :color, :background, :font, :size, :new, :split, :close, :clear, :history, :help"));
    }

    @Test
    void sequenceStopsAtFirstFailingExpression() {
        FakeUiContext ctx = new FakeUiContext() {
            @Override
            public void applyTheme(String id) {
                throw new IllegalStateException("тема недоступна");
            }
        };
        SequenceExpression sequence = new SequenceExpression(List.of(new NewTabExpression(), new ThemeExpression("dark"),
                new CloseExpression()));
        assertThrows(IllegalStateException.class, () -> sequence.interpret(ctx));
        assertEquals(List.of("new"), ctx.calls);
    }
}
