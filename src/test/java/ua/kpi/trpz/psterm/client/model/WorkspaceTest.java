package ua.kpi.trpz.psterm.client.model;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.util.List;
import org.junit.jupiter.api.Test;
import ua.kpi.trpz.psterm.client.model.SplitNode.Orientation;

class WorkspaceTest {

    private static Workspace sample() {
        PaneNode nested = new SplitNode(Orientation.VERTICAL, 0.3,
                new LeafNode("s2", "C:\\Temp"), new LeafNode("s3", "D:\\"));
        PaneNode root = new SplitNode(Orientation.HORIZONTAL, 0.5, new LeafNode("s1", "C:\\Users\\Денис"), nested);
        return new Workspace(List.of(new TabModel("Основна", root), new TabModel("Друга", new LeafNode("s4", "C:\\"))), 1);
    }

    @Test
    void roundTripPreservesTree() {
        Workspace original = sample();
        assertEquals(original, Workspace.fromJson(original.toJson()));
    }

    @Test
    void jsonHasDocumentedShape() {
        JsonObject json = JsonParser.parseString(sample().toJson()).getAsJsonObject();
        assertEquals(1, json.get("active").getAsInt());
        JsonObject root = json.getAsJsonArray("tabs").get(0).getAsJsonObject().getAsJsonObject("root");
        assertEquals("split", root.get("type").getAsString());
        assertEquals("h", root.get("orientation").getAsString());
        assertEquals(0.5, root.get("ratio").getAsDouble());
        JsonObject leaf = root.getAsJsonObject("first");
        assertEquals("leaf", leaf.get("type").getAsString());
        assertEquals("s1", leaf.get("sessionId").getAsString());
        assertEquals("C:\\Users\\Денис", leaf.get("cwd").getAsString());
        assertEquals("v", root.getAsJsonObject("second").get("orientation").getAsString());
    }

    @Test
    void emptyWorkspaceRoundTrips() {
        Workspace empty = new Workspace(List.of(), 0);
        assertEquals(empty, Workspace.fromJson(empty.toJson()));
    }

    @Test
    void leavesAreListedInVisualOrder() {
        List<String> ids = ((SplitNode) sample().tabs().get(0).root()).leaves().stream().map(LeafNode::sessionId).toList();
        assertEquals(List.of("s1", "s2", "s3"), ids);
    }

    @Test
    void mapLeavesReplacesSessionsKeepingShape() {
        PaneNode mapped = sample().tabs().get(0).root().mapLeaves(leaf -> new LeafNode("new-" + leaf.sessionId(), leaf.cwd()));
        assertEquals(List.of("new-s1", "new-s2", "new-s3"), mapped.leaves().stream().map(LeafNode::sessionId).toList());
        assertTrue(mapped instanceof SplitNode);
        assertEquals(0.5, ((SplitNode) mapped).ratio());
    }

    @Test
    void rejectsMalformedJson() {
        assertThrows(IllegalArgumentException.class, () -> Workspace.fromJson("{"));
        assertThrows(IllegalArgumentException.class, () -> Workspace.fromJson(""));
        assertThrows(IllegalArgumentException.class, () -> Workspace.fromJson("[]"));
        assertThrows(IllegalArgumentException.class, () -> Workspace.fromJson("{\"tabs\":[]}"));
        assertThrows(IllegalArgumentException.class, () -> Workspace.fromJson("{\"tabs\":\"x\",\"active\":0}"));
    }

    @Test
    void rejectsUnknownNodeTypeAndOrientation() {
        String unknownType = "{\"tabs\":[{\"title\":\"t\",\"root\":{\"type\":\"grid\"}}],\"active\":0}";
        String unknownOrientation = "{\"tabs\":[{\"title\":\"t\",\"root\":{\"type\":\"split\",\"orientation\":\"x\","
                + "\"ratio\":0.5,\"first\":{\"type\":\"leaf\",\"sessionId\":\"a\",\"cwd\":\"c\"},"
                + "\"second\":{\"type\":\"leaf\",\"sessionId\":\"b\",\"cwd\":\"c\"}}}],\"active\":0}";
        assertThrows(IllegalArgumentException.class, () -> Workspace.fromJson(unknownType));
        assertThrows(IllegalArgumentException.class, () -> Workspace.fromJson(unknownOrientation));
    }

    @Test
    void rejectsMissingLeafFields() {
        String json = "{\"tabs\":[{\"title\":\"t\",\"root\":{\"type\":\"leaf\",\"sessionId\":\"a\"}}],\"active\":0}";
        assertThrows(IllegalArgumentException.class, () -> Workspace.fromJson(json));
    }

    @Test
    void rejectsActiveIndexOutOfRange() {
        LeafNode leaf = new LeafNode("a", "c");
        assertThrows(IllegalArgumentException.class, () -> new Workspace(List.of(new TabModel("t", leaf)), 1));
        assertThrows(IllegalArgumentException.class, () -> new Workspace(List.of(), -1));
    }

    @Test
    void rejectsRatioOutsideOpenUnitInterval() {
        LeafNode leaf = new LeafNode("a", "c");
        assertThrows(IllegalArgumentException.class, () -> new SplitNode(Orientation.HORIZONTAL, 0, leaf, leaf));
        assertThrows(IllegalArgumentException.class, () -> new SplitNode(Orientation.HORIZONTAL, 1, leaf, leaf));
        assertThrows(IllegalArgumentException.class, () -> new SplitNode(Orientation.HORIZONTAL, Double.NaN, leaf, leaf));
    }
}
