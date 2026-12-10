package ua.kpi.trpz.psterm.client.model;

import com.google.gson.Gson;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParseException;
import com.google.gson.JsonParser;
import java.util.ArrayList;
import java.util.List;

/** Перетворення {@link Workspace} у JSON формату {@code {tabs:[{title,root}],active}} і назад. */
final class WorkspaceCodec {

    private static final Gson GSON = new Gson();

    private WorkspaceCodec() {
    }

    static String write(Workspace workspace) {
        JsonArray tabs = new JsonArray();
        for (TabModel tab : workspace.tabs()) {
            JsonObject json = new JsonObject();
            json.addProperty("title", tab.title());
            json.add("root", writeNode(tab.root()));
            tabs.add(json);
        }
        JsonObject root = new JsonObject();
        root.add("tabs", tabs);
        root.addProperty("active", workspace.active());
        return GSON.toJson(root);
    }

    static Workspace read(String json) {
        try {
            JsonObject root = JsonParser.parseString(json).getAsJsonObject();
            List<TabModel> tabs = new ArrayList<>();
            for (JsonElement element : require(root, "tabs").getAsJsonArray()) {
                JsonObject tab = element.getAsJsonObject();
                tabs.add(new TabModel(require(tab, "title").getAsString(), readNode(require(tab, "root").getAsJsonObject())));
            }
            return new Workspace(tabs, require(root, "active").getAsInt());
        } catch (JsonParseException | IllegalStateException | ClassCastException | UnsupportedOperationException
                 | NumberFormatException e) {
            throw new IllegalArgumentException("Некоректна розкладка: " + e.getMessage(), e);
        }
    }

    private static JsonObject writeNode(PaneNode node) {
        JsonObject json = new JsonObject();
        switch (node) {
            case LeafNode leaf -> {
                json.addProperty("type", "leaf");
                json.addProperty("sessionId", leaf.sessionId());
                json.addProperty("cwd", leaf.cwd());
            }
            case SplitNode split -> {
                json.addProperty("type", "split");
                json.addProperty("orientation", split.orientation().code());
                json.addProperty("ratio", split.ratio());
                json.add("first", writeNode(split.first()));
                json.add("second", writeNode(split.second()));
            }
        }
        return json;
    }

    private static PaneNode readNode(JsonObject json) {
        String type = require(json, "type").getAsString();
        return switch (type) {
            case "leaf" -> new LeafNode(require(json, "sessionId").getAsString(), require(json, "cwd").getAsString());
            case "split" -> new SplitNode(
                    SplitNode.Orientation.fromCode(require(json, "orientation").getAsString()),
                    require(json, "ratio").getAsDouble(),
                    readNode(require(json, "first").getAsJsonObject()),
                    readNode(require(json, "second").getAsJsonObject()));
            default -> throw new IllegalArgumentException("Невідомий тип вузла: " + type);
        };
    }

    private static JsonElement require(JsonObject json, String field) {
        JsonElement value = json.get(field);
        if (value == null || value.isJsonNull()) {
            throw new IllegalArgumentException("Відсутнє поле '" + field + "'");
        }
        return value;
    }
}
