package ua.kpi.trpz.psterm.server.store;

import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import ua.kpi.trpz.psterm.protocol.dto.HistoryEntry;

/** Історія виконаних команд по сесіях; для кожної сесії зберігається не більше {@code maxPerSession} записів. */
public final class HistoryRepository {

    public static final int DEFAULT_MAX_PER_SESSION = 5000;

    private final Database database;
    private final int maxPerSession;

    public HistoryRepository(Database database) {
        this(database, DEFAULT_MAX_PER_SESSION);
    }

    public HistoryRepository(Database database, int maxPerSession) {
        this.database = database;
        this.maxPerSession = maxPerSession;
    }

    /** Додає запис і прибирає найстаріші, якщо ліміт перевищено. */
    public void add(String sessionId, HistoryEntry entry) {
        database.transaction(c -> {
            try (PreparedStatement ps = c.prepareStatement(
                    "INSERT INTO command_history (session_id, line, exit_code, started_at, duration_ms) "
                            + "VALUES (?, ?, ?, ?, ?)")) {
                ps.setString(1, sessionId);
                ps.setString(2, entry.line());
                ps.setObject(3, entry.exitCode());
                ps.setString(4, entry.startedAt());
                ps.setLong(5, entry.durationMs());
                ps.executeUpdate();
            }
            try (PreparedStatement ps = c.prepareStatement(
                    "DELETE FROM command_history WHERE session_id = ? AND id <= "
                            + "(SELECT id FROM command_history WHERE session_id = ? ORDER BY id DESC LIMIT 1 OFFSET ?)")) {
                ps.setString(1, sessionId);
                ps.setString(2, sessionId);
                ps.setInt(3, maxPerSession);
                ps.executeUpdate();
            }
            return null;
        });
    }

    /** Останні {@code limit} записів сесії від найстарішого до найновішого. */
    public List<HistoryEntry> recent(String sessionId, int limit) {
        List<HistoryEntry> entries = database.transaction(c -> {
            try (PreparedStatement ps = c.prepareStatement(
                    "SELECT line, exit_code, started_at, duration_ms FROM command_history "
                            + "WHERE session_id = ? ORDER BY id DESC LIMIT ?")) {
                ps.setString(1, sessionId);
                ps.setInt(2, limit);
                try (ResultSet rs = ps.executeQuery()) {
                    List<HistoryEntry> result = new ArrayList<>();
                    while (rs.next()) {
                        String line = rs.getString(1);
                        int exitCode = rs.getInt(2);
                        Integer exit = rs.wasNull() ? null : exitCode;
                        result.add(new HistoryEntry(line, exit, rs.getString(3), rs.getLong(4)));
                    }
                    return result;
                }
            }
        });
        Collections.reverse(entries);
        return entries;
    }
}
