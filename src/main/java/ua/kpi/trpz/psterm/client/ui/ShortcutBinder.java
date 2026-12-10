package ua.kpi.trpz.psterm.client.ui;

import java.awt.event.ActionEvent;
import java.awt.event.InputEvent;
import java.awt.event.KeyEvent;
import java.util.EnumMap;
import java.util.Map;
import javax.swing.AbstractAction;
import javax.swing.Action;
import javax.swing.JComponent;
import javax.swing.JRootPane;
import javax.swing.KeyStroke;

/** Єдине місце, де гарячі клавіші вікна пов'язуються з діями; ті самі дії використовує меню. */
final class ShortcutBinder {

    private static final int CTRL = InputEvent.CTRL_DOWN_MASK;
    private static final int CTRL_SHIFT = InputEvent.CTRL_DOWN_MASK | InputEvent.SHIFT_DOWN_MASK;

    /** Дії вікна з їхніми клавішами. */
    enum Shortcut {
        NEW_TAB("Нова вкладка", KeyStroke.getKeyStroke(KeyEvent.VK_T, CTRL_SHIFT)),
        CLOSE_PANE("Закрити панель", KeyStroke.getKeyStroke(KeyEvent.VK_W, CTRL_SHIFT)),
        SPLIT_HORIZONTAL("Розділити горизонтально", KeyStroke.getKeyStroke(KeyEvent.VK_D, CTRL_SHIFT)),
        SPLIT_VERTICAL("Розділити вертикально", KeyStroke.getKeyStroke(KeyEvent.VK_E, CTRL_SHIFT)),
        NEXT_TAB("Наступна вкладка", KeyStroke.getKeyStroke(KeyEvent.VK_TAB, CTRL)),
        PREVIOUS_TAB("Попередня вкладка", KeyStroke.getKeyStroke(KeyEvent.VK_TAB, CTRL_SHIFT)),
        CLEAR("Очистити вивід", KeyStroke.getKeyStroke(KeyEvent.VK_L, CTRL)),
        SETTINGS("Параметри…", KeyStroke.getKeyStroke(KeyEvent.VK_COMMA, CTRL));

        private final String title;
        private final KeyStroke keyStroke;

        Shortcut(String title, KeyStroke keyStroke) {
            this.title = title;
            this.keyStroke = keyStroke;
        }

        KeyStroke keyStroke() {
            return keyStroke;
        }
    }

    private ShortcutBinder() {
    }

    /** Прив'язує клавіші до обробників у межах вікна й повертає дії для меню. */
    static Map<Shortcut, Action> bind(JRootPane root, Map<Shortcut, Runnable> handlers) {
        Map<Shortcut, Action> actions = new EnumMap<>(Shortcut.class);
        for (Shortcut shortcut : Shortcut.values()) {
            Runnable handler = handlers.get(shortcut);
            Action action = new AbstractAction(shortcut.title) {
                @Override
                public void actionPerformed(ActionEvent event) {
                    handler.run();
                }
            };
            action.putValue(Action.ACCELERATOR_KEY, shortcut.keyStroke);
            root.getInputMap(JComponent.WHEN_IN_FOCUSED_WINDOW).put(shortcut.keyStroke, shortcut);
            root.getActionMap().put(shortcut, action);
            actions.put(shortcut, action);
        }
        return actions;
    }
}
