package ua.kpi.trpz.psterm.client.ui;

import com.formdev.flatlaf.FlatClientProperties;
import java.awt.Container;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.CompletionException;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import java.util.function.BiConsumer;
import java.util.function.Consumer;
import javax.swing.JButton;
import javax.swing.JTabbedPane;
import javax.swing.JToolBar;
import javax.swing.SwingUtilities;
import ua.kpi.trpz.psterm.client.model.ProfileSettings;
import ua.kpi.trpz.psterm.client.model.TabModel;
import ua.kpi.trpz.psterm.client.model.Workspace;
import ua.kpi.trpz.psterm.client.net.ClientEvent;
import ua.kpi.trpz.psterm.client.net.TerminalClient;
import ua.kpi.trpz.psterm.protocol.ProtocolException;
import ua.kpi.trpz.psterm.protocol.dto.HistoryEntry;
import ua.kpi.trpz.psterm.protocol.dto.OutputChunk;
import ua.kpi.trpz.psterm.protocol.dto.Responses;

/**
 * Вкладки терміналу: кожна вкладка — дерево панелей ({@link PaneContainer}), кожна панель — окрема сесія сервера.
 * Спрямовує події клієнта в потрібну панель і будує модель розкладки для збереження.
 */
final class TerminalTabs extends JTabbedPane {

    private static final int HISTORY_LIMIT = 200;

    private final TerminalClient client;
    private final ProfileSettings settings;
    private final PaneHost host;
    private final Map<String, TerminalPanel> panels = new HashMap<>();
    private final Map<String, List<ClientEvent>> early = new HashMap<>();
    private final Set<String> retired = new HashSet<>();

    TerminalTabs(TerminalClient client, ProfileSettings settings, PaneHost host) {
        this.client = client;
        this.settings = settings;
        this.host = host;
        putClientProperty(FlatClientProperties.TABBED_PANE_TAB_CLOSABLE, true);
        putClientProperty(FlatClientProperties.TABBED_PANE_TAB_CLOSE_TOOLTIPTEXT, "Закрити вкладку");
        putClientProperty(FlatClientProperties.TABBED_PANE_TAB_CLOSE_CALLBACK,
                (BiConsumer<JTabbedPane, Integer>) (tabs, index) -> closeTabAt(index));
        JButton plus = new JButton("+");
        plus.setToolTipText("Нова вкладка (Ctrl+Shift+T)");
        plus.putClientProperty(FlatClientProperties.BUTTON_TYPE, FlatClientProperties.BUTTON_TYPE_TOOLBAR_BUTTON);
        plus.setFocusable(false);
        plus.addActionListener(event -> newTab());
        JToolBar trailing = new JToolBar();
        trailing.setFloatable(false);
        trailing.add(plus);
        putClientProperty(FlatClientProperties.TABBED_PANE_TRAILING_COMPONENT, trailing);
        addChangeListener(event -> {
            TerminalPanel active = activePanel();
            if (active != null) {
                host.paneChanged(active);
            }
        });
    }

    /** Активна панель вибраної вкладки або {@code null}, якщо вкладок немає. */
    TerminalPanel activePanel() {
        return getSelectedComponent() instanceof PaneContainer root ? root.activePanel() : null;
    }

    /** Відновлює вкладки за розкладкою; сесії листків уже приєднані або створені ({@code attached}). */
    void restore(Workspace workspace, Map<String, Responses.Attach> attached,
                 Map<String, List<HistoryEntry>> history) {
        for (TabModel tab : workspace.tabs()) {
            PaneContainer root = PaneContainer.build(tab.root(), leaf -> openPanel(leaf.sessionId(), leaf.cwd(),
                    attached.get(leaf.sessionId()), history.get(leaf.sessionId())));
            addTab(tab.title(), root);
        }
        if (getTabCount() > 0) {
            setSelectedIndex(workspace.active());
        }
    }

    /** Нова вкладка із сесією, що стартує в каталозі активної панелі. */
    void newTab() {
        createSession(panel -> addTab(titleFor(panel.cwd()), new PaneContainer(panel)));
    }

    /** Розділяє активну панель; нова панель відкриває сесію в тому ж каталозі. */
    void splitActive(boolean horizontal) {
        TerminalPanel target = activePanel();
        if (target == null) {
            return;
        }
        PaneContainer root = (PaneContainer) getSelectedComponent();
        createSession(added -> {
            root.split(target, horizontal, added);
            root.setActive(added);
            host.layoutChanged();
            SwingUtilities.invokeLater(added::focusInput);
        });
    }

    /** Закриває активну панель; якщо вона остання у вкладці — закриває вкладку. */
    void closeActive() {
        TerminalPanel panel = activePanel();
        if (panel == null) {
            return;
        }
        PaneContainer root = (PaneContainer) getSelectedComponent();
        if (root.remove(panel)) {
            release(panel);
            host.layoutChanged();
            focusActive();
        } else {
            closeTabAt(getSelectedIndex());
        }
    }

    void closeTabAt(int index) {
        PaneContainer root = (PaneContainer) getComponentAt(index);
        root.panels().forEach(this::release);
        removeTabAt(index);
        host.layoutChanged();
        if (getTabCount() == 0) {
            host.tabsEmpty();
        } else {
            focusActive();
        }
    }

    /** Перемикає вкладку циклічно: {@code step} = 1 вперед, -1 назад. */
    void shiftTab(int step) {
        if (getTabCount() > 1) {
            setSelectedIndex(Math.floorMod(getSelectedIndex() + step, getTabCount()));
        }
    }

    /** Направляє подію клієнта в панель її сесії; події ще не зареєстрованої сесії чекають на панель. */
    void route(ClientEvent event) {
        String sessionId = switch (event) {
            case ClientEvent.OutputEvent e -> e.sessionId();
            case ClientEvent.CommandFinishedEvent e -> e.sessionId();
            case ClientEvent.SessionClosedEvent e -> e.sessionId();
            case ClientEvent.HostRestartedEvent e -> e.sessionId();
            case ClientEvent.ConnectionLostEvent e -> null;
        };
        if (sessionId == null) {
            new ArrayList<>(panels.values()).forEach(panel -> panel.onEvent(event));
        } else if (!retired.contains(sessionId)) {
            TerminalPanel panel = panels.get(sessionId);
            if (panel != null) {
                panel.onEvent(event);
            } else {
                early.computeIfAbsent(sessionId, id -> new ArrayList<>()).add(event);
            }
        }
    }

    /** Поточна розкладка: вкладки з деревами панелей і індекс вибраної. */
    Workspace toWorkspace() {
        List<TabModel> tabs = new ArrayList<>();
        for (int i = 0; i < getTabCount(); i++) {
            tabs.add(new TabModel(getTitleAt(i), ((PaneContainer) getComponentAt(i)).toNode()));
        }
        return new Workspace(tabs, Math.max(getSelectedIndex(), 0));
    }

    /** Робить панель активною в її вкладці. */
    void markActive(TerminalPanel panel) {
        rootOf(panel).ifPresent(root -> root.setActive(panel));
    }

    /** Оновлює заголовок вкладки панелі за її каталогом. */
    void refreshTitle(TerminalPanel panel) {
        rootOf(panel).ifPresent(root -> {
            int index = indexOfComponent(root);
            if (index >= 0 && root.panels().get(0) == panel) {
                setTitleAt(index, titleFor(panel.cwd()));
            }
        });
    }

    /** Усі відкриті панелі. */
    List<TerminalPanel> allPanels() {
        return new ArrayList<>(panels.values());
    }

    /** Назва вкладки за каталогом: ім'я останньої теки або сам корінь диска. */
    static String titleFor(String cwd) {
        Path name = Path.of(cwd).getFileName();
        return name != null ? name.toString() : cwd;
    }

    private Optional<PaneContainer> rootOf(TerminalPanel panel) {
        Container container = panel;
        while (container != null && container.getParent() != this) {
            container = container.getParent();
        }
        return container instanceof PaneContainer root ? Optional.of(root) : Optional.empty();
    }

    private void createSession(Consumer<TerminalPanel> onCreated) {
        TerminalPanel current = activePanel();
        String cwd = current == null ? null : current.cwd();
        client.createSession(null, cwd).whenComplete((created, error) -> SwingUtilities.invokeLater(() -> {
            if (error != null) {
                host.reportError("Не вдалося створити сесію: " + describe(error));
                return;
            }
            TerminalPanel panel = openPanel(created.sessionId(), created.cwd(), null, null);
            onCreated.accept(panel);
            host.layoutChanged();
            panel.focusInput();
        }));
    }

    private void addTab(String title, PaneContainer root) {
        addTab(title, null, root);
        setSelectedComponent(root);
    }

    /** Створює панель сесії, запускає її та доставляє події, що надійшли до її появи. */
    private TerminalPanel openPanel(String sessionId, String cwd, Responses.Attach attach,
                                    List<HistoryEntry> history) {
        TerminalPanel panel = new TerminalPanel(client, settings, host, sessionId, cwd);
        if (history != null) {
            panel.seedHistory(history.stream().map(HistoryEntry::line).toList());
        }
        List<OutputChunk> replay = attach == null ? List.of() : attach.replay();
        panel.start(replay, attach != null && attach.running());
        panels.put(sessionId, panel);
        List<ClientEvent> waiting = early.remove(sessionId);
        if (waiting != null) {
            waiting.forEach(panel::onEvent);
        }
        return panel;
    }

    /** Закриває сесію панелі на сервері й забуває її. */
    private void release(TerminalPanel panel) {
        String id = panel.sessionId();
        panels.remove(id);
        early.remove(id);
        retired.add(id);
        panel.dispose();
        client.closeSession(id).exceptionally(error -> null);
    }

    private void focusActive() {
        TerminalPanel panel = activePanel();
        if (panel != null) {
            SwingUtilities.invokeLater(panel::focusInput);
        }
    }

    /** Запитує в сервера останні рядки історії сесії для ↑/↓; помилки ігноруються (історія необов'язкова). */
    static List<HistoryEntry> fetchHistory(TerminalClient client, String sessionId) {
        try {
            return client.history(sessionId, HISTORY_LIMIT).get(5, TimeUnit.SECONDS);
        } catch (ExecutionException | TimeoutException e) {
            return List.of();
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            return List.of();
        }
    }

    private static String describe(Throwable error) {
        Throwable cause = error instanceof CompletionException && error.getCause() != null ? error.getCause() : error;
        return cause instanceof ProtocolException ? cause.getMessage() : String.valueOf(cause.getMessage());
    }
}
