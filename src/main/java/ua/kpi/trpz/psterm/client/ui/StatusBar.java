package ua.kpi.trpz.psterm.client.ui;

import java.awt.Color;
import java.awt.Dimension;
import javax.swing.Box;
import javax.swing.BoxLayout;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JSeparator;
import javax.swing.SwingConstants;
import javax.swing.border.EmptyBorder;
import javax.swing.border.MatteBorder;

/** Рядок стану: з'єднання, версія PowerShell, каталог активної панелі, тема й службові повідомлення. */
final class StatusBar extends JPanel {

    private static final Color OK = new Color(0x2E7D32);
    private static final Color FAILURE = new Color(0xC62828);

    private final JLabel connection = new JLabel();
    private final JLabel shell = new JLabel();
    private final JLabel cwd = new JLabel(" ");
    private final JLabel theme = new JLabel();
    private final JLabel message = new JLabel();

    StatusBar() {
        setLayout(new BoxLayout(this, BoxLayout.X_AXIS));
        setBorder(new MatteBorder(1, 0, 0, 0, new Color(0xD0D0D0)));
        setBackground(new Color(0xF3F3F3));
        setConnected(true);
        add(padded(connection));
        add(separator());
        add(padded(shell));
        add(separator());
        add(padded(cwd));
        add(Box.createHorizontalGlue());
        add(padded(message));
        add(separator());
        add(padded(theme));
        setPreferredSize(new Dimension(100, 26));
    }

    void setConnected(boolean connected) {
        connection.setText(connected ? "● Підключено" : "● Зв'язок втрачено");
        connection.setForeground(connected ? OK : FAILURE);
    }

    void setShell(String text) {
        shell.setText(text);
    }

    void setCwd(String text) {
        cwd.setText(text);
    }

    void setTheme(String text) {
        theme.setText("Тема: " + text);
    }

    /** Тимчасове повідомлення (наприклад, про помилку збереження). */
    void setMessage(String text) {
        message.setText(text);
        message.setForeground(FAILURE);
    }

    private static JLabel padded(JLabel label) {
        label.setBorder(new EmptyBorder(0, 10, 0, 10));
        return label;
    }

    private static JSeparator separator() {
        JSeparator separator = new JSeparator(SwingConstants.VERTICAL);
        separator.setMaximumSize(new Dimension(2, 16));
        return separator;
    }
}
