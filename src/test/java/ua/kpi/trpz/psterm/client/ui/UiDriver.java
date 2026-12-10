package ua.kpi.trpz.psterm.client.ui;

import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.Font;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.event.KeyEvent;
import java.awt.image.BufferedImage;
import java.lang.reflect.InvocationTargetException;
import java.util.List;
import java.util.concurrent.Callable;
import java.util.concurrent.atomic.AtomicReference;
import javax.swing.SwingUtilities;
import ua.kpi.trpz.psterm.client.net.TerminalClient;
import ua.kpi.trpz.psterm.protocol.dto.ProfileDto;
import ua.kpi.trpz.psterm.protocol.dto.Responses;

/**
 * Керує {@link MainWindow} без показу на екрані: вводить команди, чекає на завершення й малює вікно в зображення.
 * Використовується знімками екрана та інтеграційними тестами UI.
 */
public final class UiDriver implements AutoCloseable {

    private static final long TIMEOUT_MILLIS = 60_000;
    private static final int TITLE_HEIGHT = 32;

    private final MainWindow window;

    /** Створює вікно з профілем сервера, відновлює розкладку й чекає на готовність першої панелі. */
    public UiDriver(TerminalClient client, Responses.Hello hello, ProfileDto profile) throws Exception {
        window = onEdt(() -> {
            MainWindow created = new MainWindow(client, hello, ProfileMapper.toSettings(profile));
            created.setUndecorated(true);
            created.setSize(profile.windowWidth(), profile.windowHeight());
            created.addNotify();
            created.validate();
            created.restoreWorkspace();
            return created;
        });
        awaitCondition("перша панель", () -> !panels().isEmpty() && panels().stream().allMatch(TerminalPanel::isIdle));
    }

    /** Вводить рядок в активній панелі й чекає, поки всі панелі знову готові до введення. */
    public void run(String line) throws Exception {
        TerminalPanel panel = onEdt(window.tabs()::activePanel);
        int expected = onEdt(() -> window.tabs().allPanels().size()) + createdBy(line);
        onEdt(() -> {
            panel.runCommand(line);
            return null;
        });
        settle(expected);
    }

    /** Скільки нових панелей створять службові команди {@code :new} і {@code :split} рядка. */
    private static int createdBy(String line) {
        if (!line.stripLeading().startsWith(":")) {
            return 0;
        }
        int created = 0;
        for (String statement : line.split(";")) {
            String name = statement.strip();
            if (name.startsWith(":new") || name.startsWith(":split")) {
                created++;
            }
        }
        return created;
    }

    /** Вводить рядок у панелі вибраної вкладки з індексом {@code index} (зліва направо, згори вниз). */
    public void runIn(int index, String line) throws Exception {
        onEdt(() -> {
            window.tabs().markActive(panels().get(index));
            return null;
        });
        run(line);
    }

    /** Починає команду, не чекаючи завершення. */
    public void start(String line) throws Exception {
        TerminalPanel panel = onEdt(window.tabs()::activePanel);
        onEdt(() -> {
            panel.runCommand(line);
            return null;
        });
    }

    /** Імітує Ctrl+C в активній панелі й чекає на повернення підказки. */
    public void cancel() throws Exception {
        onEdt(() -> {
            window.tabs().activePanel().cancelOrCopy();
            return null;
        });
        settle();
    }

    /** Підставляє текст у рядок введення активної панелі без відправки. */
    public void type(String text) throws Exception {
        onEdt(() -> {
            window.tabs().activePanel().typeText(text);
            return null;
        });
    }

    /** Робить вікно «видимим» далеко за межами екрана: потрібно для клавіш рівня вікна (вони вимагають {@code isShowing}). */
    public void showOffscreen() throws Exception {
        onEdt(() -> {
            window.setLocation(-32000, -32000);
            window.setVisible(true);
            return null;
        });
    }

    /** Задає висоту вікна (без заголовка, що малюється окремо). */
    public void setHeight(int height) throws Exception {
        onEdt(() -> {
            window.setSize(window.getWidth(), height);
            window.validate();
            return null;
        });
    }

    /** Підганяє висоту вікна під вміст активної панелі й {@code freeLines} вільних рядків. */
    public void fit(int freeLines) throws Exception {
        onEdt(() -> {
            window.validate();
            javax.swing.JTextPane pane = window.tabs().activePanel().textPane();
            int viewport = pane.getParent().getHeight();
            int chrome = window.getHeight() - viewport;
            int line = pane.getFontMetrics(pane.getFont()).getHeight();
            window.setSize(window.getWidth(), chrome + pane.getPreferredSize().height + freeLines * line);
            window.validate();
            return null;
        });
    }

    /** Натискає клавішу так, ніби її отримала активна панель; повертає, чи її хтось обробив. */
    public boolean press(int keyCode, int modifiers) throws Exception {
        boolean handled = onEdt(() -> {
            KeyEvent event = new KeyEvent(window.tabs().activePanel().textPane(), KeyEvent.KEY_PRESSED,
                    System.currentTimeMillis(), modifiers, keyCode, KeyEvent.CHAR_UNDEFINED);
            return SwingUtilities.processKeyBindings(event);
        });
        Thread.sleep(100);
        return handled;
    }

    /** Чекає, поки всі панелі повернуться до введення, і кількість панелей досягне {@code expected}. */
    public void settleAt(int expected) throws Exception {
        settle(expected);
    }

    /** Кількість вкладок. */
    public int tabCount() throws Exception {
        return onEdt(() -> window.tabs().getTabCount());
    }

    /** Кількість усіх панелей у всіх вкладках. */
    public int paneCount() throws Exception {
        return onEdt(() -> window.tabs().allPanels().size());
    }

    /** Індекс вибраної вкладки. */
    public int selectedTab() throws Exception {
        return onEdt(() -> window.tabs().getSelectedIndex());
    }

    /** Текст рядка введення активної панелі. */
    public String inputText() throws Exception {
        return onEdt(() -> window.tabs().activePanel().inputText());
    }

    public void selectTab(int index) throws Exception {
        onEdt(() -> {
            window.tabs().setSelectedIndex(index);
            return null;
        });
    }

    /** Панелі вибраної вкладки. */
    List<TerminalPanel> panels() {
        try {
            return onEdt(() -> window.tabs().getSelectedComponent() instanceof PaneContainer root
                    ? root.panels() : List.of());
        } catch (Exception e) {
            throw new IllegalStateException(e);
        }
    }

    /** Текст документа активної панелі. */
    public String activeText() throws Exception {
        return onEdt(() -> window.tabs().activePanel().documentText());
    }

    /** Зображення вікна 1:1 разом із намальованим заголовком. */
    public BufferedImage windowImage() throws Exception {
        return onEdt(() -> {
            window.validate();
            for (TerminalPanel panel : window.tabs().allPanels()) {
                panel.scrollToEnd();
            }
            TerminalPanel active = window.tabs().activePanel();
            if (active != null) {
                active.showCaret();
            }
            window.validate();
            int width = window.getRootPane().getWidth();
            int height = window.getRootPane().getHeight();
            BufferedImage image = new BufferedImage(width, height + TITLE_HEIGHT, BufferedImage.TYPE_INT_RGB);
            Graphics2D g = image.createGraphics();
            smooth(g);
            drawTitleBar(g, "PSTerminal", width, true);
            g.translate(0, TITLE_HEIGHT);
            window.getRootPane().paint(g);
            g.dispose();
            return image;
        });
    }

    /** Зображення діалогу налаштувань із заголовком. */
    public BufferedImage settingsImage() throws Exception {
        return onEdt(() -> {
            SettingsDialog dialog = window.settingsDialog();
            dialog.pack();
            dialog.validate();
            int width = dialog.getContentPane().getWidth();
            int height = dialog.getContentPane().getHeight();
            BufferedImage image = new BufferedImage(width, height + TITLE_HEIGHT, BufferedImage.TYPE_INT_RGB);
            Graphics2D g = image.createGraphics();
            smooth(g);
            drawTitleBar(g, "Параметри", width, false);
            g.translate(0, TITLE_HEIGHT);
            dialog.getContentPane().paint(g);
            g.dispose();
            return image;
        });
    }

    /** Зберігає розмір і розкладку, закриває з'єднання клієнта; сервер і сесії лишаються. */
    @Override
    public void close() throws Exception {
        onEdt(() -> {
            window.shutdown();
            return null;
        });
    }

    private void settle() throws Exception {
        settle(-1);
    }

    /** Чекає, поки кількість панелей досягне {@code expected} (якщо задано), усі вони чекають на введення й стан стабільний. */
    private void settle(int expected) throws Exception {
        int stable = 0;
        int count = -1;
        long deadline = System.currentTimeMillis() + TIMEOUT_MILLIS;
        while (stable < 3) {
            if (System.currentTimeMillis() > deadline) {
                throw new IllegalStateException("Панелі не повернулися до введення за " + TIMEOUT_MILLIS / 1000 + " с");
            }
            Thread.sleep(80);
            int now = onEdt(() -> window.tabs().allPanels().size());
            boolean idle = onEdt(() -> window.tabs().allPanels().stream().allMatch(TerminalPanel::isIdle));
            stable = idle && now == count && (expected < 0 || now == expected) ? stable + 1 : 0;
            count = now;
        }
    }

    private void awaitCondition(String what, Callable<Boolean> condition) throws Exception {
        long deadline = System.currentTimeMillis() + TIMEOUT_MILLIS;
        while (!onEdt(condition)) {
            if (System.currentTimeMillis() > deadline) {
                throw new IllegalStateException("Не дочекались: " + what);
            }
            Thread.sleep(50);
        }
    }

    private static void smooth(Graphics2D g) {
        g.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
        g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
    }

    private static void drawTitleBar(Graphics2D g, String title, int width, boolean windowButtons) {
        g.setColor(new Color(0xF3F3F3));
        g.fillRect(0, 0, width, TITLE_HEIGHT);
        g.setColor(new Color(0xD0D0D0));
        g.drawLine(0, TITLE_HEIGHT - 1, width, TITLE_HEIGHT - 1);
        g.setColor(new Color(0x2B5797));
        g.fillRoundRect(10, 8, 18, 16, 4, 4);
        g.setColor(Color.WHITE);
        g.setFont(new Font("Consolas", Font.BOLD, 11));
        g.drawString(">_", 12, 20);
        g.setColor(new Color(0x202020));
        g.setFont(new Font("Segoe UI", Font.PLAIN, 13));
        g.drawString(title, 36, 21);
        if (windowButtons) {
            g.setStroke(new BasicStroke(1.2f));
            int x = width - 140;
            g.drawLine(x + 18, 16, x + 28, 16);
            g.drawRect(x + 62, 11, 10, 10);
            g.drawLine(x + 106, 11, x + 116, 21);
            g.drawLine(x + 116, 11, x + 106, 21);
        } else {
            g.setStroke(new BasicStroke(1.2f));
            g.drawLine(width - 30, 11, width - 20, 21);
            g.drawLine(width - 20, 11, width - 30, 21);
        }
    }

    private static <T> T onEdt(Callable<T> task) throws Exception {
        if (SwingUtilities.isEventDispatchThread()) {
            return task.call();
        }
        AtomicReference<T> result = new AtomicReference<>();
        try {
            SwingUtilities.invokeAndWait(() -> {
                try {
                    result.set(task.call());
                } catch (Exception e) {
                    throw new IllegalStateException(e);
                }
            });
        } catch (InvocationTargetException e) {
            Throwable cause = e.getCause() instanceof IllegalStateException && e.getCause().getCause() != null
                    ? e.getCause().getCause() : e.getCause();
            throw cause instanceof Exception exception ? exception : e;
        }
        return result.get();
    }
}
