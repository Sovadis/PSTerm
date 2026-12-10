package ua.kpi.trpz.psterm.client.ui;

import java.awt.BorderLayout;
import java.awt.Color;
import java.awt.Component;
import java.awt.Dimension;
import java.awt.FlowLayout;
import java.awt.Font;
import java.awt.FontMetrics;
import java.awt.Frame;
import java.awt.GraphicsEnvironment;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.GridBagConstraints;
import java.awt.GridBagLayout;
import java.awt.Insets;
import java.awt.event.FocusAdapter;
import java.awt.event.FocusEvent;
import java.awt.event.InputEvent;
import java.awt.event.KeyEvent;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.awt.image.BufferedImage;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Objects;
import java.util.TreeSet;
import javax.swing.DefaultComboBoxModel;
import javax.swing.DefaultListCellRenderer;
import javax.swing.Icon;
import javax.swing.JButton;
import javax.swing.JColorChooser;
import javax.swing.JComboBox;
import javax.swing.JComponent;
import javax.swing.JDialog;
import javax.swing.JLabel;
import javax.swing.JList;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.JSpinner;
import javax.swing.JTable;
import javax.swing.JTextField;
import javax.swing.KeyStroke;
import javax.swing.ListSelectionModel;
import javax.swing.SpinnerNumberModel;
import javax.swing.border.EmptyBorder;
import javax.swing.table.AbstractTableModel;
import javax.swing.table.DefaultTableCellRenderer;
import ua.kpi.trpz.psterm.client.command.ApplyThemeCommand;
import ua.kpi.trpz.psterm.client.command.CommandHistory;
import ua.kpi.trpz.psterm.client.command.SetBackgroundCommand;
import ua.kpi.trpz.psterm.client.command.SetFontCommand;
import ua.kpi.trpz.psterm.client.command.SetTokenColorCommand;
import ua.kpi.trpz.psterm.client.command.SetWindowSizeCommand;
import ua.kpi.trpz.psterm.client.highlight.TokenKind;
import ua.kpi.trpz.psterm.client.model.ProfileSettings;
import ua.kpi.trpz.psterm.client.theme.ThemeFactory;
import ua.kpi.trpz.psterm.client.theme.ThemeRegistry;

/**
 * Немодальний діалог налаштувань: тема, кольори конструкцій, фон, шрифт, розмір вікна, оболонка.
 * Кожна зміна виконується командою через {@link CommandHistory}, тому її можна скасувати (Ctrl+Z) і повторити (Ctrl+Y).
 */
final class SettingsDialog extends JDialog {

    private static final String[] KIND_TITLES = {
        "Команда", "Параметр", "Змінна", "Рядок", "Число", "Коментар", "Оператор", "Ключове слово", "Тип", "Шлях"
    };

    private final ProfileSettings settings;
    private final CommandHistory history;
    private final JComboBox<ThemeFactory> theme = new JComboBox<>(new DefaultComboBoxModel<>(
            ThemeRegistry.ids().stream().map(ThemeRegistry::get).toArray(ThemeFactory[]::new)));
    private final JButton background = new JButton();
    private final JComboBox<String> family = new JComboBox<>();
    private final JSpinner fontSize = new JSpinner(
            new SpinnerNumberModel(14, ProfileSettings.MIN_FONT_SIZE, ProfileSettings.MAX_FONT_SIZE, 1));
    private final JSpinner width = new JSpinner(new SpinnerNumberModel(1100, ProfileSettings.MIN_WINDOW_WIDTH,
            ProfileSettings.MAX_WINDOW_WIDTH, 10));
    private final JSpinner height = new JSpinner(new SpinnerNumberModel(700, ProfileSettings.MIN_WINDOW_HEIGHT,
            ProfileSettings.MAX_WINDOW_HEIGHT, 10));
    private final JTextField shellPath = new JTextField(28);
    private final SyntaxColorsModel colors = new SyntaxColorsModel();
    private final JTable colorTable = new JTable(colors);
    private final JButton undo = new JButton("Скасувати зміну");
    private final JButton redo = new JButton("Повторити");
    private boolean updating;

    SettingsDialog(Frame owner, ProfileSettings settings, CommandHistory history) {
        super(owner, "Параметри", false);
        this.settings = settings;
        this.history = history;
        setContentPane(buildContent());
        installActions();
        settings.addChangeListener(changed -> refresh());
        history.addChangeListener(this::refreshButtons);
        refresh();
        pack();
        setLocationRelativeTo(owner);
    }

    private JPanel buildContent() {
        JPanel form = new JPanel(new GridBagLayout());
        form.setBorder(new EmptyBorder(14, 16, 8, 16));
        GridBagConstraints c = new GridBagConstraints();
        c.insets = new Insets(4, 4, 4, 4);
        c.anchor = GridBagConstraints.WEST;

        theme.setRenderer(new DefaultListCellRenderer() {
            @Override
            public Component getListCellRendererComponent(JList<?> list, Object value, int index,
                                                                   boolean selected, boolean focus) {
                return super.getListCellRendererComponent(list, ((ThemeFactory) value).displayName(), index, selected,
                        focus);
            }
        });
        theme.addActionListener(event -> {
            ThemeFactory chosen = (ThemeFactory) theme.getSelectedItem();
            if (!updating && chosen != null && !chosen.id().equals(settings.getThemeId())) {
                history.execute(new ApplyThemeCommand(settings, chosen));
            }
        });
        family.setModel(new DefaultComboBoxModel<>(monospaceFamilies(settings.getFontFamily()).toArray(String[]::new)));
        family.addActionListener(event -> {
            String chosen = (String) family.getSelectedItem();
            if (!updating && chosen != null && !chosen.equals(settings.getFontFamily())) {
                history.execute(new SetFontCommand(settings, chosen, settings.getFontSize()));
            }
        });
        fontSize.addChangeListener(event -> {
            int size = (Integer) fontSize.getValue();
            if (!updating && size != settings.getFontSize()) {
                history.execute(new SetFontCommand(settings, settings.getFontFamily(), size));
            }
        });
        width.setEditor(new JSpinner.NumberEditor(width, "#"));
        height.setEditor(new JSpinner.NumberEditor(height, "#"));
        width.addChangeListener(event -> windowSizeEdited());
        height.addChangeListener(event -> windowSizeEdited());
        background.addActionListener(event -> chooseBackground());
        shellPath.setToolTipText("Порожньо — автовизначення (pwsh, потім powershell). Діє для нових сесій.");
        shellPath.addActionListener(event -> commitShellPath());
        shellPath.addFocusListener(new FocusAdapter() {
            @Override
            public void focusLost(FocusEvent event) {
                commitShellPath();
            }
        });

        addRow(form, c, 0, "Тема:", theme);
        addRow(form, c, 1, "Колір фону:", background);
        JPanel font = new JPanel(new FlowLayout(FlowLayout.LEFT, 0, 0));
        family.setPrototypeDisplayValue("Cascadia Mono SemiLight");
        font.add(family);
        font.add(new JLabel("   Розмір:  "));
        font.add(fontSize);
        addRow(form, c, 2, "Шрифт:", font);
        JPanel size = new JPanel(new FlowLayout(FlowLayout.LEFT, 0, 0));
        size.add(width);
        size.add(new JLabel("  ×  "));
        size.add(height);
        addRow(form, c, 3, "Розмір вікна:", size);
        addRow(form, c, 4, "Оболонка:", shellPath);

        colorTable.setSelectionMode(ListSelectionModel.SINGLE_SELECTION);
        colorTable.setRowHeight(26);
        colorTable.getColumnModel().getColumn(0).setPreferredWidth(180);
        colorTable.getColumnModel().getColumn(1).setPreferredWidth(160);
        colorTable.getColumnModel().getColumn(1).setCellRenderer(new ColorCellRenderer());
        colorTable.setFillsViewportHeight(true);
        colorTable.addMouseListener(new MouseAdapter() {
            @Override
            public void mouseClicked(MouseEvent event) {
                if (event.getClickCount() == 2) {
                    chooseTokenColor();
                }
            }
        });
        JScrollPane tablePane = new JScrollPane(colorTable);
        tablePane.setPreferredSize(new Dimension(380, 10 * 26 + 28));
        JButton change = new JButton("Змінити колір…");
        change.addActionListener(event -> chooseTokenColor());
        c.gridx = 0;
        c.gridy = 5;
        c.gridwidth = 2;
        c.insets = new Insets(14, 4, 4, 4);
        form.add(padded(new JLabel("Кольори підсвічування конструкцій:")), c);
        c.gridy = 6;
        c.insets = new Insets(4, 4, 4, 4);
        c.fill = GridBagConstraints.BOTH;
        form.add(tablePane, c);
        c.gridy = 7;
        c.fill = GridBagConstraints.NONE;
        form.add(change, c);

        JButton reset = new JButton("Скинути до теми");
        reset.addActionListener(event -> history.execute(
                new ApplyThemeCommand(settings, ThemeRegistry.get(settings.getThemeId()))));
        JButton close = new JButton("Закрити");
        close.addActionListener(event -> setVisible(false));
        undo.addActionListener(event -> history.undo());
        redo.addActionListener(event -> history.redo());
        JPanel buttons = new JPanel(new FlowLayout(FlowLayout.RIGHT, 8, 8));
        buttons.add(undo);
        buttons.add(redo);
        buttons.add(reset);
        buttons.add(close);

        JPanel content = new JPanel(new BorderLayout());
        content.add(form, BorderLayout.CENTER);
        content.add(buttons, BorderLayout.SOUTH);
        return content;
    }

    private static void addRow(JPanel form, GridBagConstraints c, int row, String label, JComponent field) {
        c.gridx = 0;
        c.gridy = row;
        c.gridwidth = 1;
        c.fill = GridBagConstraints.NONE;
        form.add(padded(new JLabel(label)), c);
        c.gridx = 1;
        form.add(field, c);
    }

    private static JLabel padded(JLabel label) {
        label.setBorder(new EmptyBorder(0, 0, 0, 4));
        return label;
    }

    private void installActions() {
        getRootPane().registerKeyboardAction(event -> history.undo(),
                KeyStroke.getKeyStroke(KeyEvent.VK_Z, InputEvent.CTRL_DOWN_MASK), JComponent.WHEN_IN_FOCUSED_WINDOW);
        getRootPane().registerKeyboardAction(event -> history.redo(),
                KeyStroke.getKeyStroke(KeyEvent.VK_Y, InputEvent.CTRL_DOWN_MASK), JComponent.WHEN_IN_FOCUSED_WINDOW);
        getRootPane().registerKeyboardAction(event -> setVisible(false),
                KeyStroke.getKeyStroke(KeyEvent.VK_ESCAPE, 0), JComponent.WHEN_IN_FOCUSED_WINDOW);
        background.setPreferredSize(new Dimension(150, 28));
        background.setIcon(new SwatchIcon(0xFFFFFF));
    }

    private void windowSizeEdited() {
        int newWidth = (Integer) width.getValue();
        int newHeight = (Integer) height.getValue();
        if (!updating && (newWidth != settings.getWindowWidth() || newHeight != settings.getWindowHeight())) {
            history.execute(new SetWindowSizeCommand(settings, newWidth, newHeight));
        }
    }

    private void commitShellPath() {
        String text = shellPath.getText().strip();
        String value = text.isEmpty() ? null : text;
        if (!updating && !Objects.equals(value, settings.getShellPath())) {
            settings.setShellPath(value);
        }
    }

    private void chooseBackground() {
        Color chosen = JColorChooser.showDialog(this, "Колір фону", new Color(settings.getBackgroundRgb()));
        if (chosen != null) {
            history.execute(new SetBackgroundCommand(settings, chosen.getRGB() & 0xFFFFFF));
        }
    }

    private void chooseTokenColor() {
        int row = colorTable.getSelectedRow();
        if (row < 0) {
            return;
        }
        TokenKind kind = SyntaxColorsModel.KINDS.get(row);
        Color chosen = JColorChooser.showDialog(this, "Колір: " + KIND_TITLES[row],
                new Color(settings.getSyntaxColor(kind)));
        if (chosen != null) {
            history.execute(new SetTokenColorCommand(settings, kind, chosen.getRGB() & 0xFFFFFF));
        }
    }

    /** Синхронізує елементи керування з налаштуваннями (після зміни з діалогу, команди {@code :…} або скасування). */
    private void refresh() {
        updating = true;
        try {
            theme.setSelectedItem(ThemeRegistry.get(settings.getThemeId()));
            background.setIcon(new SwatchIcon(settings.getBackgroundRgb()));
            background.setText(hex(settings.getBackgroundRgb()));
            family.setSelectedItem(settings.getFontFamily());
            fontSize.setValue(settings.getFontSize());
            width.setValue(settings.getWindowWidth());
            height.setValue(settings.getWindowHeight());
            if (!shellPath.hasFocus()) {
                shellPath.setText(settings.getShellPath() == null ? "" : settings.getShellPath());
            }
            colors.fireTableDataChanged();
        } finally {
            updating = false;
        }
        refreshButtons();
    }

    private void refreshButtons() {
        undo.setEnabled(history.canUndo());
        redo.setEnabled(history.canRedo());
    }

    /** Знімок діалогу для документації; діалог не показується на екрані. */
    BufferedImage snapshot() {
        BufferedImage image = new BufferedImage(getContentPane().getWidth(), getContentPane().getHeight(),
                BufferedImage.TYPE_INT_RGB);
        Graphics2D g = image.createGraphics();
        getContentPane().paint(g);
        g.dispose();
        return image;
    }

    static String hex(int rgb) {
        return String.format("#%06X", rgb & 0xFFFFFF);
    }

    /** Моноширинні родини з підтримкою кирилиці, що є в системі; поточна родина додається завжди. */
    static List<String> monospaceFamilies(String current) {
        BufferedImage canvas = new BufferedImage(1, 1, BufferedImage.TYPE_INT_RGB);
        Graphics2D g = canvas.createGraphics();
        TreeSet<String> result = new TreeSet<>(String.CASE_INSENSITIVE_ORDER);
        for (String name : GraphicsEnvironment.getLocalGraphicsEnvironment().getAvailableFontFamilyNames()) {
            Font font = new Font(name, Font.PLAIN, 14);
            FontMetrics metrics = g.getFontMetrics(font);
            if (metrics.charWidth('i') == metrics.charWidth('W') && font.canDisplay('Ж')) {
                result.add(name);
            }
        }
        g.dispose();
        result.add(current);
        return new ArrayList<>(result);
    }

    /** Таблиця «вид конструкції — колір» над налаштуваннями профілю. */
    private final class SyntaxColorsModel extends AbstractTableModel {

        static final List<TokenKind> KINDS = Arrays.stream(TokenKind.values())
                .filter(kind -> kind != TokenKind.PLAIN).toList();

        @Override
        public int getRowCount() {
            return KINDS.size();
        }

        @Override
        public int getColumnCount() {
            return 2;
        }

        @Override
        public String getColumnName(int column) {
            return column == 0 ? "Конструкція" : "Колір";
        }

        @Override
        public Object getValueAt(int row, int column) {
            return column == 0 ? KIND_TITLES[row] + " (" + KINDS.get(row) + ")"
                    : settings.getSyntaxColor(KINDS.get(row));
        }
    }

    private static final class ColorCellRenderer extends DefaultTableCellRenderer {

        @Override
        public Component getTableCellRendererComponent(JTable table, Object value, boolean selected,
                                                                boolean focus, int row, int column) {
            int rgb = (Integer) value;
            super.getTableCellRendererComponent(table, hex(rgb), selected, focus, row, column);
            setIcon(new SwatchIcon(rgb));
            return this;
        }
    }

    /** Кольорова позначка з тонкою рамкою. */
    private record SwatchIcon(int rgb) implements Icon {

        @Override
        public void paintIcon(Component c, Graphics g, int x, int y) {
            g.setColor(new Color(rgb));
            g.fillRect(x, y, getIconWidth(), getIconHeight());
            g.setColor(Color.GRAY);
            g.drawRect(x, y, getIconWidth() - 1, getIconHeight() - 1);
        }

        @Override
        public int getIconWidth() {
            return 36;
        }

        @Override
        public int getIconHeight() {
            return 16;
        }
    }
}
