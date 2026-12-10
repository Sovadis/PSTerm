package ua.kpi.trpz.psterm.client.ui;

import java.awt.event.ActionEvent;
import java.awt.event.KeyEvent;
import java.util.function.Consumer;
import java.util.function.Predicate;
import javax.swing.AbstractAction;
import javax.swing.Action;
import javax.swing.JComponent;
import javax.swing.JTextPane;
import javax.swing.KeyStroke;
import javax.swing.text.AbstractDocument;
import javax.swing.text.AttributeSet;
import javax.swing.text.BadLocationException;
import javax.swing.text.DefaultEditorKit;
import javax.swing.text.DocumentFilter;
import javax.swing.text.StyledDocument;
import ua.kpi.trpz.psterm.client.highlight.PowerShellLexer;
import ua.kpi.trpz.psterm.client.highlight.Token;
import ua.kpi.trpz.psterm.client.highlight.TokenKind;

/**
 * Рядок введення в кінці документа терміналу: захищає вивід і підказку від редагування, обробляє Enter,
 * ↑/↓ (історія), Home, Esc і підсвічує введений текст лексером PowerShell кольорами профілю.
 */
final class InputLineController {

    private static final String ESCAPE_ACTION = "psterm-clear-input";

    private final JTextPane pane;
    private final StyledDocument document;
    private final TerminalStyles styles;
    private final Consumer<String> submitHandler;
    private final InputHistory history = new InputHistory();
    private int start;
    private boolean editable;
    private boolean internal;

    InputLineController(JTextPane pane, TerminalStyles styles, Consumer<String> submitHandler) {
        this.pane = pane;
        this.document = pane.getStyledDocument();
        this.styles = styles;
        this.submitHandler = submitHandler;
        ((AbstractDocument) document).setDocumentFilter(new GuardFilter());
        bindKeys();
    }

    InputHistory history() {
        return history;
    }

    boolean isEditable() {
        return editable;
    }

    /** Позиція, з якої починається редагований рядок введення. */
    int start() {
        return start;
    }

    /** Поточний текст рядка введення. */
    String text() {
        try {
            return document.getText(start, document.getLength() - start);
        } catch (BadLocationException e) {
            throw new IllegalStateException(e);
        }
    }

    /** Робить кінець документа початком нового рядка введення. */
    void begin() {
        start = document.getLength();
        editable = true;
    }

    /** Закриває рядок введення для редагування (команда виконується або сесію закрито). */
    void end() {
        editable = false;
    }

    /** Замінює текст рядка введення й підсвічує його; поки введення закрите, нічого не робить. */
    void setText(String text) {
        if (!editable) {
            return;
        }
        runInternal(() -> {
            try {
                document.remove(start, document.getLength() - start);
                document.insertString(start, text, styles.attributes(TokenKind.PLAIN));
            } catch (BadLocationException e) {
                throw new IllegalStateException(e);
            }
            highlight();
        });
        pane.setCaretPosition(document.getLength());
    }

    /** Виконує зміну документа в обхід захисту; вкладені виклики допускаються. */
    void runInternal(Runnable change) {
        boolean outer = internal;
        internal = true;
        try {
            change.run();
        } finally {
            internal = outer;
        }
    }

    /** Фарбує текст рядка введення за лексемами. */
    void highlight() {
        int length = document.getLength() - start;
        if (length <= 0) {
            return;
        }
        try {
            String text = document.getText(start, length);
            document.setCharacterAttributes(start, length, styles.attributes(TokenKind.PLAIN), false);
            for (Token token : PowerShellLexer.tokenize(text)) {
                document.setCharacterAttributes(start + token.start(), token.end() - token.start(),
                        styles.attributes(token.kind()), false);
            }
        } catch (BadLocationException e) {
            throw new IllegalStateException(e);
        }
    }

    /** Відправляє поточний рядок так, ніби натиснуто Enter. */
    void submit() {
        if (!editable) {
            return;
        }
        String line = text();
        history.add(line);
        submitHandler.accept(line);
    }

    private void bindKeys() {
        override(DefaultEditorKit.insertBreakAction, event -> {
            submit();
            return true;
        });
        override(DefaultEditorKit.upAction, event -> navigate(true));
        override(DefaultEditorKit.downAction, event -> navigate(false));
        override(DefaultEditorKit.beginLineAction, event -> {
            if (editable && pane.getCaretPosition() >= start) {
                pane.setCaretPosition(start);
                return true;
            }
            return false;
        });
        override(DefaultEditorKit.selectionBeginLineAction, event -> {
            if (editable && pane.getCaretPosition() >= start) {
                pane.moveCaretPosition(start);
                return true;
            }
            return false;
        });
        override(DefaultEditorKit.backwardAction, event ->
                editable && pane.getCaretPosition() == start && pane.getSelectionStart() == pane.getSelectionEnd());
        pane.getInputMap(JComponent.WHEN_FOCUSED).put(KeyStroke.getKeyStroke(KeyEvent.VK_ESCAPE, 0), ESCAPE_ACTION);
        pane.getActionMap().put(ESCAPE_ACTION, new AbstractAction() {
            @Override
            public void actionPerformed(ActionEvent event) {
                if (editable) {
                    setText("");
                }
            }
        });
    }

    private boolean navigate(boolean older) {
        if (!editable) {
            return false;
        }
        (older ? history.previous(text()) : history.next()).ifPresent(this::setText);
        return true;
    }

    /** Замінює стандартну дію редактора обробником; якщо той повертає {@code false} — виконується стандартна. */
    private void override(String name, Predicate<ActionEvent> handler) {
        Action original = pane.getActionMap().get(name);
        pane.getActionMap().put(name, new AbstractAction() {
            @Override
            public void actionPerformed(ActionEvent event) {
                if (!handler.test(event) && original != null) {
                    original.actionPerformed(event);
                }
            }
        });
    }

    /** Пропускає лише зміни рядка введення; вставку поза ним спрямовує в кінець документа. */
    private final class GuardFilter extends DocumentFilter {

        @Override
        public void insertString(FilterBypass bypass, int offset, String text, AttributeSet attrs)
                throws BadLocationException {
            replace(bypass, offset, 0, text, attrs);
        }

        @Override
        public void remove(FilterBypass bypass, int offset, int length) throws BadLocationException {
            if (internal) {
                super.remove(bypass, offset, length);
                return;
            }
            int from = Math.max(offset, start);
            int cut = offset + length - from;
            if (!editable || cut <= 0) {
                return;
            }
            super.remove(bypass, from, cut);
            highlight();
        }

        @Override
        public void replace(FilterBypass bypass, int offset, int length, String text,
                            AttributeSet attrs) throws BadLocationException {
            if (internal) {
                super.replace(bypass, offset, length, text, attrs);
                return;
            }
            if (!editable) {
                return;
            }
            String clean = text == null ? "" : sanitize(text);
            int at = offset;
            int cut = length;
            if (offset < start) {
                if (clean.isEmpty()) {
                    remove(bypass, offset, length);
                    return;
                }
                at = document.getLength();
                cut = 0;
            }
            super.replace(bypass, at, cut, clean, styles.attributes(TokenKind.PLAIN));
            highlight();
            if (at != offset) {
                pane.setCaretPosition(document.getLength());
            }
        }
    }

    /** Рядок введення однорядковий: переводи рядка стають пробілами, табуляція — відступом. */
    static String sanitize(String text) {
        return text.replaceAll("\\s*\\R\\s*", " ").replace("\t", "    ");
    }
}
