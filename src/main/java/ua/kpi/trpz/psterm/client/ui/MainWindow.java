package ua.kpi.trpz.psterm.client.ui;

import java.awt.BorderLayout;
import java.awt.Dimension;
import java.awt.Frame;
import java.awt.event.WindowAdapter;
import java.awt.event.WindowEvent;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.CompletionException;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import java.util.function.Consumer;
import java.util.stream.Collectors;
import javax.swing.Action;
import javax.swing.JFrame;
import javax.swing.JMenu;
import javax.swing.JMenuBar;
import javax.swing.JMenuItem;
import javax.swing.JOptionPane;
import javax.swing.SwingUtilities;
import ua.kpi.trpz.psterm.client.command.CommandHistory;
import ua.kpi.trpz.psterm.client.interpreter.UiContext;
import ua.kpi.trpz.psterm.client.model.LeafNode;
import ua.kpi.trpz.psterm.client.model.PaneNode;
import ua.kpi.trpz.psterm.client.model.ProfileSettings;
import ua.kpi.trpz.psterm.client.model.TabModel;
import ua.kpi.trpz.psterm.client.model.Workspace;
import ua.kpi.trpz.psterm.client.net.ClientEvent;
import ua.kpi.trpz.psterm.client.net.ConnectionState;
import ua.kpi.trpz.psterm.client.net.TerminalClient;
import ua.kpi.trpz.psterm.client.theme.ThemeRegistry;
import ua.kpi.trpz.psterm.protocol.dto.HistoryEntry;
import ua.kpi.trpz.psterm.protocol.dto.Responses;
import ua.kpi.trpz.psterm.protocol.dto.SessionInfo;

/** Головне вікно: меню, вкладки терміналів, рядок стану; зберігає розмір вікна й розкладку при закритті. */
final class MainWindow extends JFrame implements PaneHost {

    static final String WORKSPACE_NAME = "default";
    private static final long SAVE_TIMEOUT_SECONDS = 3;
    private static final long REQUEST_TIMEOUT_SECONDS = 30;

    private final TerminalClient client;
    private final Responses.Hello hello;
    private final ProfileSettings settings;
    private final CommandHistory commandHistory = new CommandHistory();
    private final TerminalTabs tabs;
    private final StatusBar status = new StatusBar();
    private final UiContextImpl uiContext;
    private final Consumer<ProfileSettings> profileSaver = this::saveProfile;
    private SettingsDialog settingsDialog;
    private boolean layoutRestored;

    MainWindow(TerminalClient client, Responses.Hello hello, ProfileSettings settings) {
        super("PSTerminal");
        this.client = client;
        this.hello = hello;
        this.settings = settings;
        this.tabs = new TerminalTabs(client, settings, this);
        this.uiContext = new UiContextImpl(settings, commandHistory, tabs);
        setDefaultCloseOperation(DO_NOTHING_ON_CLOSE);
        add(tabs, BorderLayout.CENTER);
        add(status, BorderLayout.SOUTH);
        setJMenuBar(createMenuBar());
        setMinimumSize(new Dimension(500, 320));
        setSize(settings.getWindowWidth(), settings.getWindowHeight());
        setLocationRelativeTo(null);
        status.setShell("PowerShell " + hello.shell().version());
        status.setTheme(ThemeRegistry.get(settings.getThemeId()).displayName());
        settings.addChangeListener(profileSaver);
        settings.addChangeListener(this::settingsChanged);
        client.addEventListener(event -> SwingUtilities.invokeLater(() -> onClientEvent(event)));
        addWindowListener(new WindowAdapter() {
            @Override
            public void windowClosing(WindowEvent event) {
                shutdown();
            }
        });
    }

    TerminalTabs tabs() {
        return tabs;
    }

    SettingsDialog settingsDialog() {
        if (settingsDialog == null) {
            settingsDialog = new SettingsDialog(this, settings, commandHistory);
        }
        return settingsDialog;
    }

    /** Відновлює розкладку з бази: живі сесії приєднуються з відтворенням виводу, решта створюється заново. */
    void restoreWorkspace() {
        Thread.ofPlatform().daemon().name("restore-workspace").start(() -> {
            try {
                Prepared prepared = prepareWorkspace();
                SwingUtilities.invokeLater(() -> finishRestore(prepared));
            } catch (CompletionException | InterruptedException | ExecutionException | TimeoutException e) {
                SwingUtilities.invokeLater(() -> reportError("Не вдалося відкрити сесії: " + e.getMessage()));
            }
        });
    }

    @Override
    public UiContext uiContext() {
        return uiContext;
    }

    @Override
    public void paneFocused(TerminalPanel panel) {
        tabs.markActive(panel);
        updateStatus();
    }

    @Override
    public void paneChanged(TerminalPanel panel) {
        tabs.refreshTitle(panel);
        updateStatus();
        layoutChanged();
    }

    @Override
    public void layoutChanged() {
        if (layoutRestored && client.state() != ConnectionState.DISCONNECTED) {
            client.saveWorkspace(WORKSPACE_NAME, tabs.toWorkspace().toJson()).exceptionally(error -> null);
        }
    }

    @Override
    public void tabsEmpty() {
        dispatchEvent(new WindowEvent(this, WindowEvent.WINDOW_CLOSING));
    }

    @Override
    public void reportError(String message) {
        status.setMessage(message);
    }

    /** Зберігає розмір вікна й розкладку, закриває з'єднання (сервер і сесії продовжують працювати) і вікно. */
    void shutdown() {
        settings.removeChangeListener(profileSaver);
        if (getExtendedState() == Frame.NORMAL) {
            try {
                settings.setWindowSize(getWidth(), getHeight());
            } catch (IllegalArgumentException ignored) {
                // розмір поза допустимими межами профілю: лишається попередній
            }
        }
        try {
            client.saveProfile(ProfileMapper.toDto(settings)).get(SAVE_TIMEOUT_SECONDS, TimeUnit.SECONDS);
            if (layoutRestored) {
                client.saveWorkspace(WORKSPACE_NAME, tabs.toWorkspace().toJson())
                        .get(SAVE_TIMEOUT_SECONDS, TimeUnit.SECONDS);
            }
        } catch (ExecutionException | TimeoutException e) {
            // збереження недоступне (наприклад, зв'язок втрачено): закриваємо вікно без нього
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
        client.close();
        dispose();
    }

    private record Prepared(Workspace workspace, Map<String, Responses.Attach> attached,
                            Map<String, List<HistoryEntry>> history) {
    }

    private Prepared prepareWorkspace() throws InterruptedException, ExecutionException, TimeoutException {
        Optional<String> json = client.loadWorkspace(WORKSPACE_NAME).get(REQUEST_TIMEOUT_SECONDS, TimeUnit.SECONDS);
        Workspace saved = json.map(MainWindow::parseOrNull).filter(layout -> !layout.tabs().isEmpty()).orElse(null);
        Set<String> live = client.listSessions().get(REQUEST_TIMEOUT_SECONDS, TimeUnit.SECONDS).stream()
                .map(SessionInfo::id).collect(Collectors.toSet());
        Map<String, Responses.Attach> attached = new HashMap<>();
        Map<String, List<HistoryEntry>> history = new HashMap<>();
        List<TabModel> tabModels = new ArrayList<>();
        List<TabModel> source = saved != null ? saved.tabs()
                : List.of(new TabModel("PowerShell", new LeafNode("", "")));
        for (TabModel tab : source) {
            PaneNode root = tab.root();
            tabModels.add(new TabModel(tab.title(), root.mapLeaves(leaf -> resolve(leaf, live, attached, history))));
        }
        return new Prepared(new Workspace(tabModels, saved == null ? 0 : saved.active()), attached, history);
    }

    /** Приєднує живу сесію листка або створює нову в його каталозі. */
    private LeafNode resolve(LeafNode leaf, Set<String> live, Map<String, Responses.Attach> attached,
                             Map<String, List<HistoryEntry>> history) {
        try {
            if (live.contains(leaf.sessionId())) {
                try {
                    Responses.Attach attach = client.attach(leaf.sessionId())
                            .get(REQUEST_TIMEOUT_SECONDS, TimeUnit.SECONDS);
                    attached.put(leaf.sessionId(), attach);
                    history.put(leaf.sessionId(), TerminalTabs.fetchHistory(client, leaf.sessionId()));
                    return new LeafNode(leaf.sessionId(), attach.cwd());
                } catch (ExecutionException e) {
                    // сесію закрито між list і attach: створюємо нову
                }
            }
            String cwd = leaf.cwd().isBlank() ? null : leaf.cwd();
            Responses.CreateSession created = client.createSession(null, cwd)
                    .get(REQUEST_TIMEOUT_SECONDS, TimeUnit.SECONDS);
            return new LeafNode(created.sessionId(), created.cwd());
        } catch (ExecutionException | TimeoutException e) {
            throw new CompletionException(e.getCause() != null ? e.getCause() : e);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new CompletionException(e);
        }
    }

    private static Workspace parseOrNull(String json) {
        try {
            return Workspace.fromJson(json);
        } catch (IllegalArgumentException e) {
            return null;
        }
    }

    private void finishRestore(Prepared prepared) {
        tabs.restore(prepared.workspace(), prepared.attached(), prepared.history());
        layoutRestored = true;
        TerminalPanel active = tabs.activePanel();
        if (active != null) {
            active.focusInput();
        }
        updateStatus();
        layoutChanged();
    }

    private void onClientEvent(ClientEvent event) {
        if (event instanceof ClientEvent.ConnectionLostEvent) {
            status.setConnected(false);
        }
        tabs.route(event);
    }

    private void updateStatus() {
        TerminalPanel active = tabs.activePanel();
        status.setCwd(active == null ? " " : active.cwd());
    }

    private void settingsChanged(ProfileSettings changed) {
        status.setTheme(ThemeRegistry.get(changed.getThemeId()).displayName());
        if (getExtendedState() == Frame.NORMAL
                && (getWidth() != changed.getWindowWidth() || getHeight() != changed.getWindowHeight())) {
            setSize(changed.getWindowWidth(), changed.getWindowHeight());
        }
    }

    private void saveProfile(ProfileSettings changed) {
        client.saveProfile(ProfileMapper.toDto(changed)).whenComplete((saved, error) -> {
            if (error != null) {
                SwingUtilities.invokeLater(() -> reportError("Не вдалося зберегти налаштування"));
            }
        });
    }

    private JMenuBar createMenuBar() {
        Map<ShortcutBinder.Shortcut, Runnable> handlers = new EnumMap<>(ShortcutBinder.Shortcut.class);
        handlers.put(ShortcutBinder.Shortcut.NEW_TAB, tabs::newTab);
        handlers.put(ShortcutBinder.Shortcut.CLOSE_PANE, tabs::closeActive);
        handlers.put(ShortcutBinder.Shortcut.SPLIT_HORIZONTAL, () -> tabs.splitActive(true));
        handlers.put(ShortcutBinder.Shortcut.SPLIT_VERTICAL, () -> tabs.splitActive(false));
        handlers.put(ShortcutBinder.Shortcut.NEXT_TAB, () -> tabs.shiftTab(1));
        handlers.put(ShortcutBinder.Shortcut.PREVIOUS_TAB, () -> tabs.shiftTab(-1));
        handlers.put(ShortcutBinder.Shortcut.CLEAR, uiContext::clearOutput);
        handlers.put(ShortcutBinder.Shortcut.SETTINGS, () -> {
            SettingsDialog dialog = settingsDialog();
            dialog.setVisible(true);
            dialog.toFront();
        });
        Map<ShortcutBinder.Shortcut, Action> actions = ShortcutBinder.bind(getRootPane(), handlers);

        JMenu file = new JMenu("Файл");
        file.add(actions.get(ShortcutBinder.Shortcut.NEW_TAB));
        file.add(actions.get(ShortcutBinder.Shortcut.CLOSE_PANE));
        file.addSeparator();
        JMenuItem exit = new JMenuItem("Вихід");
        exit.addActionListener(event -> dispatchEvent(new WindowEvent(this, WindowEvent.WINDOW_CLOSING)));
        file.add(exit);

        JMenu view = new JMenu("Вигляд");
        view.add(actions.get(ShortcutBinder.Shortcut.SPLIT_HORIZONTAL));
        view.add(actions.get(ShortcutBinder.Shortcut.SPLIT_VERTICAL));
        view.addSeparator();
        view.add(actions.get(ShortcutBinder.Shortcut.CLEAR));
        view.add(actions.get(ShortcutBinder.Shortcut.NEXT_TAB));
        view.add(actions.get(ShortcutBinder.Shortcut.PREVIOUS_TAB));

        JMenu options = new JMenu("Параметри");
        options.add(actions.get(ShortcutBinder.Shortcut.SETTINGS));

        JMenu help = new JMenu("Довідка");
        JMenuItem commands = new JMenuItem("Службові команди");
        commands.addActionListener(event -> uiContext.showHelp());
        JMenuItem about = new JMenuItem("Про програму");
        about.addActionListener(event -> JOptionPane.showMessageDialog(this,
                "PSTerminal 1.0 — графічний термінал PowerShell\nСервер " + hello.serverVersion()
                        + ", PowerShell " + hello.shell().version() + "\nКаталог даних: " + hello.dataDir(),
                "Про програму", JOptionPane.INFORMATION_MESSAGE));
        help.add(commands);
        help.add(about);

        JMenuBar bar = new JMenuBar();
        bar.add(file);
        bar.add(view);
        bar.add(options);
        bar.add(help);
        return bar;
    }
}
