package ua.kpi.trpz.psterm.client.model;

import java.util.List;

/** Розкладка робочого простору: вкладки та індекс активної. */
public record Workspace(List<TabModel> tabs, int active) {

    public Workspace {
        tabs = List.copyOf(tabs);
        if (active < 0 || active > Math.max(tabs.size() - 1, 0)) {
            throw new IllegalArgumentException("Індекс активної вкладки поза межами: " + active);
        }
    }

    /** JSON для збереження в таблиці {@code workspace}. */
    public String toJson() {
        return WorkspaceCodec.write(this);
    }

    /** Відновлює розкладку з JSON; для некоректних даних — {@link IllegalArgumentException}. */
    public static Workspace fromJson(String json) {
        return WorkspaceCodec.read(json);
    }
}
