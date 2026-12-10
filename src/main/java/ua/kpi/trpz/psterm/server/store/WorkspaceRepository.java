package ua.kpi.trpz.psterm.server.store;

import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.time.Instant;
import java.util.Optional;

/** Збережені розкладки робочого простору (JSON-рядок за іменем). */
public final class WorkspaceRepository {

    private final Database database;

    public WorkspaceRepository(Database database) {
        this.database = database;
    }

    public Optional<String> load(String name) {
        return database.transaction(c -> {
            try (PreparedStatement ps = c.prepareStatement("SELECT layout_json FROM workspace WHERE name = ?")) {
                ps.setString(1, name);
                try (ResultSet rs = ps.executeQuery()) {
                    return rs.next() ? Optional.of(rs.getString(1)) : Optional.empty();
                }
            }
        });
    }

    public void save(String name, String layoutJson) {
        database.transaction(c -> {
            try (PreparedStatement ps = c.prepareStatement(
                    "INSERT INTO workspace (name, layout_json, updated_at) VALUES (?, ?, ?) "
                            + "ON CONFLICT(name) DO UPDATE SET layout_json = excluded.layout_json, "
                            + "updated_at = excluded.updated_at")) {
                ps.setString(1, name);
                ps.setString(2, layoutJson);
                ps.setString(3, Instant.now().toString());
                ps.executeUpdate();
            }
            return null;
        });
    }
}
