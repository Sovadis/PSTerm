package ua.kpi.trpz.psterm.client.ui;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.awt.Container;
import java.util.List;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import ua.kpi.trpz.psterm.client.model.LeafNode;
import ua.kpi.trpz.psterm.client.model.PaneNode;
import ua.kpi.trpz.psterm.client.model.ProfileSettings;
import ua.kpi.trpz.psterm.client.model.SplitNode;
import ua.kpi.trpz.psterm.client.net.TerminalClient;
import ua.kpi.trpz.psterm.transport.PipeTransport;

class PaneContainerTest {

    private final ProfileSettings settings = new ProfileSettings();
    private final RecordingHost host = new RecordingHost();
    private TerminalClient client;

    @BeforeEach
    void setUp() {
        PipeTransport.Pair pair = PipeTransport.pair();
        pair.second().setReceiver(line -> { });
        pair.second().setCloseListener(() -> { });
        pair.second().start();
        client = new TerminalClient(pair.first());
    }

    @AfterEach
    void tearDown() {
        client.close();
    }

    private TerminalPanel panel(String id) {
        TerminalPanel panel = new TerminalPanel(client, settings, host, id, "C:\\" + id);
        panel.start(List.of(), false);
        return panel;
    }

    private static void layout(Container container) {
        container.doLayout();
        for (java.awt.Component child : container.getComponents()) {
            if (child instanceof Container nested) {
                layout(nested);
            }
        }
    }

    @Test
    void singlePanelIsALeaf() {
        TerminalPanel a = panel("a");

        PaneNode node = new PaneContainer(a).toNode();

        assertEquals(new LeafNode("a", "C:\\a"), node);
    }

    @Test
    void splittingPutsTheNewPanelNextToTheOldOne() {
        TerminalPanel a = panel("a");
        TerminalPanel b = panel("b");
        PaneContainer root = new PaneContainer(a);

        root.split(a, false, b);

        assertEquals(List.of(a, b), root.panels());
        SplitNode split = assertInstanceOf(SplitNode.class, root.toNode());
        assertEquals(SplitNode.Orientation.VERTICAL, split.orientation());
        assertEquals(0.5, split.ratio(), 1e-9);
    }

    @Test
    void horizontalSplitStacksThePanels() {
        TerminalPanel a = panel("a");
        PaneContainer root = new PaneContainer(a);

        root.split(a, true, panel("b"));

        assertEquals(SplitNode.Orientation.HORIZONTAL, ((SplitNode) root.toNode()).orientation());
    }

    @Test
    void splitsNestRecursively() {
        TerminalPanel a = panel("a");
        TerminalPanel b = panel("b");
        TerminalPanel c = panel("c");
        PaneContainer root = new PaneContainer(a);
        root.split(a, false, b);
        root.split(b, true, c);

        assertEquals(List.of(a, b, c), root.panels());
        SplitNode outer = (SplitNode) root.toNode();
        SplitNode inner = assertInstanceOf(SplitNode.class, outer.second());
        assertEquals(List.of("b", "c"), inner.leaves().stream().map(LeafNode::sessionId).toList());
    }

    @Test
    void closingAPaneCollapsesTheSplit() {
        TerminalPanel a = panel("a");
        TerminalPanel b = panel("b");
        PaneContainer root = new PaneContainer(a);
        root.split(a, false, b);

        assertTrue(root.remove(a));

        assertEquals(List.of(b), root.panels());
        assertEquals(new LeafNode("b", "C:\\b"), root.toNode());
    }

    @Test
    void closingAPaneInANestedSplitKeepsTheOuterSplit() {
        TerminalPanel a = panel("a");
        TerminalPanel b = panel("b");
        TerminalPanel c = panel("c");
        PaneContainer root = new PaneContainer(a);
        root.split(a, false, b);
        root.split(b, true, c);

        assertTrue(root.remove(c));

        SplitNode split = assertInstanceOf(SplitNode.class, root.toNode());
        assertEquals(new LeafNode("a", "C:\\a"), split.first());
        assertEquals(new LeafNode("b", "C:\\b"), split.second());
    }

    @Test
    void theOnlyPaneCannotBeRemoved() {
        TerminalPanel a = panel("a");
        PaneContainer root = new PaneContainer(a);

        assertFalse(root.remove(a));
        assertEquals(List.of(a), root.panels());
    }

    @Test
    void activePanelFallsBackToTheFirstWhenTheActiveOneIsClosed() {
        TerminalPanel a = panel("a");
        TerminalPanel b = panel("b");
        PaneContainer root = new PaneContainer(a);
        root.split(a, false, b);
        root.setActive(b);
        assertSame(b, root.activePanel());

        root.remove(b);

        assertSame(a, root.activePanel());
    }

    @Test
    void containerIsBuiltFromTheModelWithTheSavedDividerRatio() {
        PaneNode model = new SplitNode(SplitNode.Orientation.VERTICAL, 0.25, new LeafNode("a", "C:\\a"),
                new SplitNode(SplitNode.Orientation.HORIZONTAL, 0.5, new LeafNode("b", "C:\\b"),
                        new LeafNode("c", "C:\\c")));

        PaneContainer root = PaneContainer.build(model, leaf -> panel(leaf.sessionId()));
        root.setSize(1000, 600);
        layout(root);

        assertEquals(List.of("a", "b", "c"), root.panels().stream().map(TerminalPanel::sessionId).toList());
        SplitNode rebuilt = (SplitNode) root.toNode();
        assertEquals(SplitNode.Orientation.VERTICAL, rebuilt.orientation());
        assertEquals(0.25, rebuilt.ratio(), 0.02);
    }
}
