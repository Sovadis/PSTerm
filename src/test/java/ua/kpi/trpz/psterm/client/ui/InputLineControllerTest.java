package ua.kpi.trpz.psterm.client.ui;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.awt.event.ActionEvent;
import java.util.ArrayList;
import java.util.List;
import javax.swing.JTextPane;
import javax.swing.text.BadLocationException;
import javax.swing.text.DefaultEditorKit;
import javax.swing.text.StyleConstants;
import javax.swing.text.StyledDocument;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import ua.kpi.trpz.psterm.client.highlight.TokenKind;
import ua.kpi.trpz.psterm.client.model.ProfileSettings;

class InputLineControllerTest {

    private static final String PROMPT = "PS> ";

    private final List<String> submitted = new ArrayList<>();
    private ProfileSettings settings;
    private JTextPane pane;
    private StyledDocument document;
    private InputLineController input;

    @BeforeEach
    void setUp() throws BadLocationException {
        settings = new ProfileSettings();
        pane = new JTextPane();
        document = pane.getStyledDocument();
        input = new InputLineController(pane, new TerminalStyles(settings), submitted::add);
        input.runInternal(() -> {
            try {
                document.insertString(0, "output line\n" + PROMPT, null);
            } catch (BadLocationException e) {
                throw new IllegalStateException(e);
            }
        });
        input.begin();
    }

    private void press(String actionName) {
        pane.getActionMap().get(actionName).actionPerformed(new ActionEvent(pane, ActionEvent.ACTION_PERFORMED, ""));
    }

    private int colorAt(int offset) {
        return StyleConstants.getForeground(document.getCharacterElement(offset).getAttributes()).getRGB() & 0xFFFFFF;
    }

    private String fullText() throws BadLocationException {
        return document.getText(0, document.getLength());
    }

    @Test
    void typedTextBecomesTheInputLine() throws BadLocationException {
        document.insertString(document.getLength(), "Get-Date", null);

        assertEquals("Get-Date", input.text());
    }

    @Test
    void inputIsHighlightedWithTheProfileColors() throws BadLocationException {
        document.insertString(document.getLength(), "Get-Date -Format 5", null);

        assertEquals(settings.getSyntaxColor(TokenKind.COMMAND), colorAt(input.start()));
        assertEquals(settings.getSyntaxColor(TokenKind.PARAMETER), colorAt(input.start() + 9));
        assertEquals(settings.getSyntaxColor(TokenKind.NUMBER), colorAt(input.start() + 17));
    }

    @Test
    void highlightFollowsEdits() throws BadLocationException {
        document.insertString(document.getLength(), "abc", null);
        document.insertString(input.start(), "$", null);

        assertEquals(settings.getSyntaxColor(TokenKind.VARIABLE), colorAt(input.start()));
    }

    @Test
    void outputAndPromptCannotBeEdited() throws BadLocationException {
        document.insertString(document.getLength(), "abc", null);
        String before = fullText();

        document.remove(0, 5);
        document.remove(input.start() - 2, 2);

        assertEquals(before, fullText());
    }

    @Test
    void textInsertedIntoTheOutputGoesToTheEndOfTheLine() throws BadLocationException {
        document.insertString(3, "xyz", null);

        assertEquals("xyz", input.text());
        assertEquals("output line\n" + PROMPT + "xyz", fullText());
    }

    @Test
    void nothingCanBeTypedWhileTheInputIsClosed() throws BadLocationException {
        input.end();

        document.insertString(document.getLength(), "abc", null);

        assertEquals("", input.text());
    }

    @Test
    void enterSubmitsTheLineAndRemembersIt() throws BadLocationException {
        document.insertString(document.getLength(), "Get-Date", null);

        press(DefaultEditorKit.insertBreakAction);

        assertEquals(List.of("Get-Date"), submitted);
        assertEquals(List.of("Get-Date"), input.history().entries());
    }

    @Test
    void enterWhileTheInputIsClosedSubmitsNothing() throws BadLocationException {
        document.insertString(document.getLength(), "Get-Date", null);
        input.end();

        press(DefaultEditorKit.insertBreakAction);

        assertTrue(submitted.isEmpty());
    }

    @Test
    void arrowsWalkThroughTheHistoryAndRestoreTheDraft() throws BadLocationException {
        input.history().addAll(List.of("first", "second"));
        document.insertString(document.getLength(), "draft", null);

        press(DefaultEditorKit.upAction);
        assertEquals("second", input.text());
        press(DefaultEditorKit.upAction);
        assertEquals("first", input.text());
        press(DefaultEditorKit.downAction);
        assertEquals("second", input.text());
        press(DefaultEditorKit.downAction);
        assertEquals("draft", input.text());
    }

    @Test
    void historyEntryIsHighlightedAfterRecall() {
        input.history().add("if ($true) { 1 }");

        press(DefaultEditorKit.upAction);

        assertEquals(settings.getSyntaxColor(TokenKind.KEYWORD), colorAt(input.start()));
    }

    @Test
    void homeMovesTheCaretToTheStartOfTheInputNotThePrompt() throws BadLocationException {
        document.insertString(document.getLength(), "abc", null);
        pane.setCaretPosition(document.getLength());

        press(DefaultEditorKit.beginLineAction);

        assertEquals(input.start(), pane.getCaretPosition());
    }

    @Test
    void leftArrowDoesNotEnterThePrompt() throws BadLocationException {
        document.insertString(document.getLength(), "abc", null);
        pane.setCaretPosition(input.start());

        press(DefaultEditorKit.backwardAction);

        assertEquals(input.start(), pane.getCaretPosition());
    }

    @Test
    void pastedLineBreaksBecomeSpaces() {
        assertEquals("a b c", InputLineController.sanitize("a\r\nb\nc"));
        assertEquals("a    b", InputLineController.sanitize("a\tb"));
    }
}
