package ua.kpi.trpz.psterm.client.ui;

import java.awt.BorderLayout;
import java.awt.Color;
import java.awt.Insets;
import java.awt.event.ActionEvent;
import java.awt.event.FocusAdapter;
import java.awt.event.FocusEvent;
import java.awt.event.InputEvent;
import java.awt.event.KeyEvent;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CompletionException;
import java.util.function.Consumer;
import javax.swing.AbstractAction;
import javax.swing.JComponent;
import javax.swing.JMenuItem;
import javax.swing.JPanel;
import javax.swing.JPopupMenu;
import javax.swing.JScrollPane;
import javax.swing.JTextPane;
import javax.swing.KeyStroke;
import javax.swing.SwingUtilities;
import javax.swing.event.PopupMenuEvent;
import javax.swing.event.PopupMenuListener;
import javax.swing.text.BadLocationException;
import javax.swing.text.Element;
import javax.swing.text.StyledDocument;
import ua.kpi.trpz.psterm.client.interpreter.ParseException;
import ua.kpi.trpz.psterm.client.interpreter.UiCommandParser;
import ua.kpi.trpz.psterm.client.model.ProfileSettings;
import ua.kpi.trpz.psterm.client.net.ClientEvent;
import ua.kpi.trpz.psterm.client.net.TerminalClient;
import ua.kpi.trpz.psterm.protocol.ProtocolException;
import ua.kpi.trpz.psterm.protocol.dto.OutputChunk;

/**
 * Панель терміналу: стилізований вивід сесії та рядок введення після підказки {@code PS <cwd>> }.
 * Усі методи викликаються з потоку UI; події клієнта сюди передає {@link TerminalTabs}.
 */
final class TerminalPanel extends JPanel {

    static final int MAX_LINES = 20_000;

    private final TerminalClient client;
    private final ProfileSettings settings;
    private final PaneHost host;
    private final String sessionId;
    private final TerminalStyles styles;
    private final JTextPane pane = new JTextPane();
    private final JScrollPane scroll = new JScrollPane(pane);
    private final StyledDocument document = pane.getStyledDocument();
    private final InputLineController input;
    private final Consumer<ProfileSettings> settingsListener = this::applySettings;
    private String cwd;
    private int promptStart = -1;
    private long lastSeq;
    private boolean running;
    private boolean closed;

    TerminalPanel(TerminalClient client, ProfileSettings settings, PaneHost host, String sessionId, String cwd) {
        super(new BorderLayout());
        this.client = client;
        this.settings = settings;
        this.host = host;
        this.sessionId = sessionId;
        this.cwd = cwd;
        this.styles = new TerminalStyles(settings);
        this.input = new InputLineController(pane, styles, this::onSubmit);
        pane.setMargin(new Insets(6, 8, 6, 8));
        pane.setFocusTraversalKeysEnabled(false);
        scroll.setBorder(null);
        add(scroll, BorderLayout.CENTER);
        bindCancelOrCopy();
        pane.setComponentPopupMenu(createContextMenu());
        pane.addFocusListener(new FocusAdapter() {
            @Override
            public void focusGained(FocusEvent event) {
                host.paneFocused(TerminalPanel.this);
            }
        });
        settings.addChangeListener(settingsListener);
        applySettings(settings);
    }

    String sessionId() {
        return sessionId;
    }

    String cwd() {
        return cwd;
    }

    /** {@code true}, якщо показано підказку й панель чекає на введення. */
    boolean isIdle() {
        return promptStart >= 0 && !running && !closed;
    }

    /** Текстовий компонент панелі (для перевірки гарячих клавіш у тестах). */
    JTextPane textPane() {
        return pane;
    }

    StyledDocument document() {
        return document;
    }

    /** Повний текст документа (вивід, підказки й введення). */
    String documentText() {
        try {
            return document.getText(0, document.getLength());
        } catch (BadLocationException e) {
            throw new IllegalStateException(e);
        }
    }

    /** Поточний текст рядка введення. */
    String inputText() {
        return input.text();
    }

    /** Рядки введення від найстарішого, включно зі службовими командами. */
    List<String> inputHistory() {
        return input.history().entries();
    }

    /** Початкове наповнення історії (з бази сервера). */
    void seedHistory(List<String> lines) {
        input.history().addAll(lines);
    }

    /** Відтворює буфер виводу приєднаної сесії й показує підказку, якщо команда не виконується. */
    void start(List<OutputChunk> replay, boolean runningNow) {
        for (OutputChunk chunk : replay) {
            appendOutput(TerminalStyles.roleOf(chunk.stream()), chunk.text());
            lastSeq = Math.max(lastSeq, chunk.seq());
        }
        if (!replay.isEmpty()) {
            appendOutput(TerminalStyles.Role.INFO, "[відновлено буфер виводу сесії]\n");
        }
        running = runningNow;
        if (!running) {
            showPrompt("");
        }
    }

    /** Обробляє подію сесії; події з уже відтвореним {@code seq} ігноруються. */
    void onEvent(ClientEvent event) {
        switch (event) {
            case ClientEvent.OutputEvent output -> {
                if (output.seq() > lastSeq) {
                    lastSeq = output.seq();
                    appendOutput(TerminalStyles.roleOf(output.stream()), output.text());
                }
            }
            case ClientEvent.CommandFinishedEvent finished -> {
                running = false;
                cwd = finished.cwd();
                refreshPrompt();
                host.paneChanged(this);
            }
            case ClientEvent.HostRestartedEvent restarted -> {
                cwd = restarted.cwd();
                host.paneChanged(this);
            }
            case ClientEvent.SessionClosedEvent closedEvent ->
                    stop("Сесію закрито: " + closedEvent.reason());
            case ClientEvent.ConnectionLostEvent lost ->
                    stop(lost.reason() + ". Введення вимкнено.");
        }
    }

    /** Друкує інформаційний текст (приглушеним кольором). */
    void printInfo(String text) {
        appendOutput(TerminalStyles.Role.INFO, text + "\n");
    }

    /** Друкує текст помилки. */
    void printError(String text) {
        appendOutput(TerminalStyles.Role.STDERR, text + "\n");
    }

    /** Друкує нумерований список введених рядків. */
    void showHistory() {
        List<String> lines = inputHistory();
        if (lines.isEmpty()) {
            printInfo("Історія порожня.");
            return;
        }
        StringBuilder text = new StringBuilder();
        for (int i = 0; i < lines.size(); i++) {
            text.append(String.format("%4d  %s%n", i + 1, lines.get(i)));
        }
        appendOutput(TerminalStyles.Role.INFO, text.toString().replace("\r", ""));
    }

    /** Очищає вивід, зберігаючи підказку й уже введений текст. */
    void clearOutput() {
        String pending = promptStart >= 0 ? removePrompt() : null;
        input.runInternal(() -> delete(0, document.getLength()));
        if (pending != null) {
            showPrompt(pending);
        }
    }

    /** Підставляє текст у рядок введення (з підсвічуванням), не відправляючи його. */
    void typeText(String text) {
        input.setText(text);
    }

    /** Вводить рядок і відправляє його, як після натискання Enter. */
    void runCommand(String line) {
        input.setText(line);
        input.submit();
    }

    /** Прокручує вивід до кінця. */
    void scrollToEnd() {
        pane.setCaretPosition(document.getLength());
        scroll.getVerticalScrollBar().setValue(scroll.getVerticalScrollBar().getMaximum());
    }

    /** Показує курсор введення навіть без фокуса (для знімків екрана). */
    void showCaret() {
        pane.getCaret().setBlinkRate(0);
        pane.getCaret().setVisible(true);
    }

    void focusInput() {
        pane.requestFocusInWindow();
    }

    /** Знімає підписку на налаштування після закриття панелі. */
    void dispose() {
        closed = true;
        settings.removeChangeListener(settingsListener);
    }

    private void onSubmit(String line) {
        host.paneFocused(this);
        input.runInternal(() -> {
            input.end();
            insert("\n", TerminalStyles.Role.STDOUT);
            promptStart = -1;
        });
        if (line.isBlank()) {
            showPrompt("");
        } else if (line.stripLeading().startsWith(":")) {
            runUiCommand(line.strip());
        } else {
            running = true;
            client.execute(sessionId, line).whenComplete((result, error) -> {
                if (error != null) {
                    SwingUtilities.invokeLater(() -> executeFailed(error));
                }
            });
        }
    }

    private void runUiCommand(String line) {
        try {
            UiCommandParser.parse(line).interpret(host.uiContext());
        } catch (ParseException e) {
            printError(e.getMessage());
        } catch (RuntimeException e) {
            printError("Не вдалося виконати команду: " + e.getMessage());
        }
        showPrompt("");
    }

    private void executeFailed(Throwable error) {
        running = false;
        printError(describe(error));
        showPrompt("");
    }

    private void stop(String message) {
        running = false;
        input.end();
        printError(message);
        closed = true;
        host.paneChanged(this);
    }

    private static String describe(Throwable error) {
        Throwable cause = error instanceof CompletionException && error.getCause() != null ? error.getCause() : error;
        return cause instanceof ProtocolException protocol ? protocol.getMessage()
                : "Помилка зв'язку із сервером: " + cause.getMessage();
    }

    private void appendOutput(TerminalStyles.Role role, String text) {
        input.runInternal(() -> {
            String pending = promptStart >= 0 ? removePrompt() : null;
            insert(text, role);
            int cut = OutputTrimmer.trimOffset(document, MAX_LINES);
            if (cut > 0) {
                delete(0, cut);
            }
            if (pending != null) {
                showPrompt(pending);
            }
        });
        followOutput();
    }

    private void refreshPrompt() {
        showPrompt(promptStart >= 0 ? removePrompt() : "");
    }

    private void showPrompt(String text) {
        if (closed) {
            return;
        }
        input.runInternal(() -> {
            if (document.getLength() > 0 && !documentText().endsWith("\n")) {
                insert("\n", TerminalStyles.Role.STDOUT);
            }
            promptStart = document.getLength();
            insert("PS ", TerminalStyles.Role.PROMPT);
            insert(cwd, TerminalStyles.Role.CWD);
            insert("> ", TerminalStyles.Role.PROMPT);
            input.begin();
            if (!text.isEmpty()) {
                input.setText(text);
            }
        });
        followOutput();
    }

    /** Видаляє підказку з введенням і повертає введений текст. */
    private String removePrompt() {
        String pending = input.text();
        input.runInternal(() -> delete(promptStart, document.getLength()));
        input.end();
        promptStart = -1;
        return pending;
    }

    private void insert(String text, Object role) {
        try {
            document.insertString(document.getLength(), text, styles.attributes(role));
        } catch (BadLocationException e) {
            throw new IllegalStateException(e);
        }
    }

    private void delete(int from, int to) {
        try {
            document.remove(from, to - from);
        } catch (BadLocationException e) {
            throw new IllegalStateException(e);
        }
    }

    private void followOutput() {
        if (pane.getSelectionStart() == pane.getSelectionEnd()) {
            pane.setCaretPosition(document.getLength());
        }
    }

    private void applySettings(ProfileSettings changed) {
        Color background = styles.background();
        pane.setBackground(background);
        pane.setFont(styles.font());
        pane.setCaretColor(new Color(styles.surface().caret()));
        pane.setSelectionColor(new Color(styles.surface().selection()));
        scroll.getViewport().setBackground(background);
        setBackground(background);
        restyle();
    }

    /** Перефарбовує весь документ за збереженими ролями фрагментів. */
    private void restyle() {
        record Run(int start, int length, Object role) {
        }
        List<Run> runs = new ArrayList<>();
        Element root = document.getDefaultRootElement();
        for (int p = 0; p < root.getElementCount(); p++) {
            Element paragraph = root.getElement(p);
            for (int i = 0; i < paragraph.getElementCount(); i++) {
                Element leaf = paragraph.getElement(i);
                Object role = leaf.getAttributes().getAttribute(TerminalStyles.ROLE);
                if (role != null) {
                    runs.add(new Run(leaf.getStartOffset(), leaf.getEndOffset() - leaf.getStartOffset(), role));
                }
            }
        }
        for (Run run : runs) {
            document.setCharacterAttributes(run.start(), run.length(), styles.attributes(run.role()), false);
        }
    }

    private void bindCancelOrCopy() {
        String name = "psterm-copy-or-cancel";
        pane.getInputMap(JComponent.WHEN_FOCUSED)
                .put(KeyStroke.getKeyStroke(KeyEvent.VK_C, InputEvent.CTRL_DOWN_MASK), name);
        pane.getActionMap().put(name, new AbstractAction() {
            @Override
            public void actionPerformed(ActionEvent event) {
                cancelOrCopy();
            }
        });
    }

    /** Ctrl+C: копіює виділене; без виділення скасовує команду або очищає введений рядок. */
    void cancelOrCopy() {
        if (pane.getSelectionStart() != pane.getSelectionEnd()) {
            pane.copy();
        } else if (running) {
            client.cancel(sessionId).exceptionally(error -> {
                SwingUtilities.invokeLater(() -> printError(describe(error)));
                return null;
            });
        } else if (input.isEditable()) {
            input.setText("");
        }
    }

    private JPopupMenu createContextMenu() {
        JPopupMenu menu = new JPopupMenu();
        JMenuItem copy = new JMenuItem("Копіювати");
        copy.addActionListener(event -> pane.copy());
        JMenuItem paste = new JMenuItem("Вставити");
        paste.addActionListener(event -> {
            pane.requestFocusInWindow();
            pane.paste();
        });
        JMenuItem selectAll = new JMenuItem("Вибрати все");
        selectAll.addActionListener(event -> pane.selectAll());
        JMenuItem clear = new JMenuItem("Очистити");
        clear.addActionListener(event -> clearOutput());
        menu.add(copy);
        menu.add(paste);
        menu.addSeparator();
        menu.add(selectAll);
        menu.add(clear);
        menu.addPopupMenuListener(new PopupMenuListener() {
            @Override
            public void popupMenuWillBecomeVisible(PopupMenuEvent event) {
                copy.setEnabled(pane.getSelectionStart() != pane.getSelectionEnd());
            }

            @Override
            public void popupMenuWillBecomeInvisible(PopupMenuEvent event) {
            }

            @Override
            public void popupMenuCanceled(PopupMenuEvent event) {
            }
        });
        return menu;
    }
}
