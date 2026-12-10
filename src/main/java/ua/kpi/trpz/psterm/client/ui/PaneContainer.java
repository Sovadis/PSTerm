package ua.kpi.trpz.psterm.client.ui;

import java.awt.BorderLayout;
import java.awt.Component;
import java.awt.event.InputEvent;
import java.awt.event.KeyEvent;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Function;
import javax.swing.InputMap;
import javax.swing.JPanel;
import javax.swing.JSplitPane;
import javax.swing.KeyStroke;
import javax.swing.SwingUtilities;
import ua.kpi.trpz.psterm.client.model.LeafNode;
import ua.kpi.trpz.psterm.client.model.PaneNode;
import ua.kpi.trpz.psterm.client.model.SplitNode;

/**
 * Вузол розкладки вкладки в Swing: або одна панель терміналу, або {@link JSplitPane} з двома вкладеними
 * контейнерами. Дерево компонентів і є джерелом істини; модель {@link PaneNode} будується з нього.
 */
final class PaneContainer extends JPanel {

    private static final double MIN_RATIO = 0.05;

    private TerminalPanel leaf;
    private RatioSplitPane split;
    private TerminalPanel active;

    PaneContainer(TerminalPanel panel) {
        super(new BorderLayout());
        setLeaf(panel);
    }

    private PaneContainer() {
        super(new BorderLayout());
    }

    /** Будує контейнер за моделлю; панелі для листків створює {@code panels}. */
    static PaneContainer build(PaneNode node, Function<LeafNode, TerminalPanel> panels) {
        return switch (node) {
            case LeafNode leafNode -> new PaneContainer(panels.apply(leafNode));
            case SplitNode splitNode -> {
                PaneContainer container = new PaneContainer();
                container.setSplit(splitNode.orientation(), splitNode.ratio(),
                        build(splitNode.first(), panels), build(splitNode.second(), panels));
                yield container;
            }
        };
    }

    /** Усі панелі зліва направо й згори вниз. */
    List<TerminalPanel> panels() {
        List<TerminalPanel> all = new ArrayList<>();
        if (leaf != null) {
            all.add(leaf);
        } else {
            all.addAll(first().panels());
            all.addAll(second().panels());
        }
        return all;
    }

    /** Остання панель, що мала фокус у цьому дереві, або перша. */
    TerminalPanel activePanel() {
        List<TerminalPanel> all = panels();
        return active != null && all.contains(active) ? active : all.get(0);
    }

    void setActive(TerminalPanel panel) {
        active = panel;
    }

    /** Розділяє панель {@code target}: поруч із нею з'являється {@code added}. */
    void split(TerminalPanel target, boolean horizontal, TerminalPanel added) {
        PaneContainer container = find(target);
        TerminalPanel old = container.leaf;
        container.leaf = null;
        container.removeAll();
        container.setSplit(horizontal ? SplitNode.Orientation.HORIZONTAL : SplitNode.Orientation.VERTICAL, 0.5,
                new PaneContainer(old), new PaneContainer(added));
    }

    /**
     * Прибирає панель, а її сусіда розгортає на місце розділення.
     *
     * @return {@code false}, якщо це єдина панель дерева — тоді закривається вся вкладка
     */
    boolean remove(TerminalPanel panel) {
        PaneContainer target = find(panel);
        PaneContainer parent = (PaneContainer) SwingUtilities.getAncestorOfClass(PaneContainer.class, target);
        if (target == this || parent == null) {
            return false;
        }
        PaneContainer sibling = parent.first() == target ? parent.second() : parent.first();
        parent.adopt(sibling);
        if (active == panel) {
            active = null;
        }
        return true;
    }

    /** Модель поточного стану дерева (з сучасними позиціями роздільників). */
    PaneNode toNode() {
        if (leaf != null) {
            return new LeafNode(leaf.sessionId(), leaf.cwd());
        }
        SplitNode.Orientation orientation = split.getOrientation() == JSplitPane.VERTICAL_SPLIT
                ? SplitNode.Orientation.HORIZONTAL : SplitNode.Orientation.VERTICAL;
        return new SplitNode(orientation, split.ratio(), first().toNode(), second().toNode());
    }

    private PaneContainer find(TerminalPanel panel) {
        if (leaf == panel) {
            return this;
        }
        if (leaf != null) {
            throw new IllegalArgumentException("Панелі немає в цьому дереві");
        }
        return first().panels().contains(panel) ? first().find(panel) : second().find(panel);
    }

    private PaneContainer first() {
        return (PaneContainer) split.getLeftComponent();
    }

    private PaneContainer second() {
        return (PaneContainer) split.getRightComponent();
    }

    private void setLeaf(TerminalPanel panel) {
        leaf = panel;
        split = null;
        removeAll();
        add(panel, BorderLayout.CENTER);
        revalidate();
        repaint();
    }

    private void setSplit(SplitNode.Orientation orientation, double ratio, PaneContainer first, PaneContainer second) {
        leaf = null;
        int swingOrientation = orientation == SplitNode.Orientation.HORIZONTAL
                ? JSplitPane.VERTICAL_SPLIT : JSplitPane.HORIZONTAL_SPLIT;
        split = new RatioSplitPane(swingOrientation, first, second, ratio);
        removeAll();
        add(split, BorderLayout.CENTER);
        revalidate();
        repaint();
    }

    private void adopt(PaneContainer sibling) {
        if (sibling.leaf != null) {
            setLeaf(sibling.leaf);
        } else {
            RatioSplitPane adopted = sibling.split;
            leaf = null;
            split = adopted;
            removeAll();
            add(adopted, BorderLayout.CENTER);
            revalidate();
            repaint();
        }
    }

    /** Роздільник, якому початкова частка першої частини задається до першого розміщення. */
    private static final class RatioSplitPane extends JSplitPane {

        private double initialRatio;

        RatioSplitPane(int orientation, Component first, Component second, double ratio) {
            super(orientation, true, first, second);
            this.initialRatio = ratio;
            setResizeWeight(0.5);
            setBorder(null);
            setDividerSize(6);
            releaseTabKeys();
        }

        /** Ctrl+Tab і Ctrl+Shift+Tab перемикають вкладки, а не фокус усередині розділювача. */
        private void releaseTabKeys() {
            InputMap keys = getInputMap(WHEN_ANCESTOR_OF_FOCUSED_COMPONENT);
            keys.put(KeyStroke.getKeyStroke(KeyEvent.VK_TAB, InputEvent.CTRL_DOWN_MASK), "none");
            keys.put(KeyStroke.getKeyStroke(KeyEvent.VK_TAB, InputEvent.CTRL_DOWN_MASK | InputEvent.SHIFT_DOWN_MASK), "none");
        }

        @Override
        public void doLayout() {
            if (initialRatio > 0 && available() > 0) {
                double ratio = initialRatio;
                initialRatio = 0;
                setDividerLocation(ratio);
            }
            super.doLayout();
        }

        /** Частка першої частини в інтервалі (0; 1). */
        double ratio() {
            int available = available();
            if (available <= 0) {
                return initialRatio > 0 ? initialRatio : 0.5;
            }
            double ratio = (double) getDividerLocation() / available;
            return Math.min(1 - MIN_RATIO, Math.max(MIN_RATIO, ratio));
        }

        private int available() {
            int size = getOrientation() == VERTICAL_SPLIT ? getHeight() : getWidth();
            return size - getDividerSize();
        }
    }
}
