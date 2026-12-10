package ua.kpi.trpz.psterm.server.store;

import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.time.Instant;

/** Записи про сесії (потрібні, щоб зберігати історію команд і знати, які сесії були відкриті). */
public final class SessionRecordRepository {

    private final Database database;

    public SessionRecordRepository(Database database) {
        this.database = database;
    }

    public void create(String id, long profileId, String title, String cwd) {
        database.transaction(c -> {
            try (PreparedStatement ps = c.prepareStatement(
                    "INSERT INTO session_record (id, profile_id, title, cwd, created_at) VALUES (?, ?, ?, ?, ?)")) {
                ps.setString(1, id);
                ps.setLong(2, profileId);
                ps.setString(3, title);
                ps.setString(4, cwd);
                ps.setString(5, Instant.now().toString());
                ps.executeUpdate();
            }
            return null;
        });
    }

    public void updateCwd(String id, String cwd) {
        database.transaction(c -> {
            try (PreparedStatement ps = c.prepareStatement("UPDATE session_record SET cwd = ? WHERE id = ?")) {
                ps.setString(1, cwd);
                ps.setString(2, id);
                ps.executeUpdate();
            }
            return null;
        });
    }

    public void markClosed(String id) {
        database.transaction(c -> {
            try (PreparedStatement ps = c.prepareStatement(
                    "UPDATE session_record SET closed_at = ? WHERE id = ? AND closed_at IS NULL")) {
                ps.setString(1, Instant.now().toString());
                ps.setString(2, id);
                ps.executeUpdate();
            }
            return null;
        });
    }

    /** Позначає закритими всі сесії, що лишилися відкритими після попереднього запуску сервера. */
    public void markAllClosed() {
        database.transaction(c -> {
            try (PreparedStatement ps = c.prepareStatement(
                    "UPDATE session_record SET closed_at = ? WHERE closed_at IS NULL")) {
                ps.setString(1, Instant.now().toString());
                ps.executeUpdate();
            }
            return null;
        });
    }

    public boolean exists(String id) {
        return database.transaction(c -> {
            try (PreparedStatement ps = c.prepareStatement("SELECT 1 FROM session_record WHERE id = ?")) {
                ps.setString(1, id);
                try (ResultSet rs = ps.executeQuery()) {
                    return rs.next();
                }
            }
        });
    }
}
