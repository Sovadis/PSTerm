package ua.kpi.trpz.psterm.server.store;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.file.Path;
import java.util.List;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import ua.kpi.trpz.psterm.protocol.dto.HistoryEntry;

class HistoryRepositoryTest {

    @TempDir
    Path dir;

    private Database database;
    private SessionRecordRepository records;

    @BeforeEach
    void open() {
        database = new Database(dir.resolve("h.db"));
        records = new SessionRecordRepository(database);
        records.create("s1", 1, "PowerShell 1", "C:\\");
        records.create("s2", 1, "PowerShell 2", "C:\\");
    }

    @AfterEach
    void close() {
        database.close();
    }

    private static HistoryEntry entry(String line) {
        return new HistoryEntry(line, 0, "2026-01-01T00:00:00Z", 12);
    }

    private static List<String> lines(List<HistoryEntry> entries) {
        return entries.stream().map(HistoryEntry::line).toList();
    }

    @Test
    void recentReturnsOldestFirst() {
        HistoryRepository history = new HistoryRepository(database);
        history.add("s1", entry("one"));
        history.add("s1", entry("two"));
        history.add("s1", entry("three"));

        assertEquals(List.of("one", "two", "three"), lines(history.recent("s1", 10)));
    }

    @Test
    void limitKeepsTheNewestEntries() {
        HistoryRepository history = new HistoryRepository(database);
        for (int i = 1; i <= 5; i++) {
            history.add("s1", entry("cmd" + i));
        }

        assertEquals(List.of("cmd4", "cmd5"), lines(history.recent("s1", 2)));
    }

    @Test
    void storesAllFieldsIncludingMissingExitCode() {
        HistoryRepository history = new HistoryRepository(database);
        history.add("s1", new HistoryEntry("cancelled", null, "2026-02-02T10:00:00Z", 345));

        HistoryEntry stored = history.recent("s1", 1).get(0);

        assertEquals("cancelled", stored.line());
        assertNull(stored.exitCode());
        assertEquals("2026-02-02T10:00:00Z", stored.startedAt());
        assertEquals(345, stored.durationMs());
    }

    @Test
    void sessionsAreIsolated() {
        HistoryRepository history = new HistoryRepository(database);
        history.add("s1", entry("a"));
        history.add("s2", entry("b"));

        assertEquals(List.of("a"), lines(history.recent("s1", 10)));
        assertEquals(List.of("b"), lines(history.recent("s2", 10)));
        assertTrue(history.recent("unknown", 10).isEmpty());
    }

    @Test
    void perSessionLimitDropsTheOldestAndLeavesOtherSessionsAlone() {
        HistoryRepository history = new HistoryRepository(database, 3);
        history.add("s2", entry("other"));
        for (int i = 1; i <= 7; i++) {
            history.add("s1", entry("cmd" + i));
        }

        assertEquals(List.of("cmd5", "cmd6", "cmd7"), lines(history.recent("s1", 100)));
        assertEquals(1, history.recent("s2", 100).size());
    }

    @Test
    void defaultLimitIs5000() {
        assertEquals(5000, HistoryRepository.DEFAULT_MAX_PER_SESSION);
    }

    @Test
    void historyIsRemovedWithItsSessionRecord() {
        HistoryRepository history = new HistoryRepository(database);
        history.add("s1", entry("a"));

        database.transaction(c -> {
            try (var statement = c.createStatement()) {
                return statement.executeUpdate("DELETE FROM session_record WHERE id = 's1'");
            }
        });

        assertTrue(history.recent("s1", 10).isEmpty());
    }

    @Test
    void historyForUnknownSessionViolatesTheForeignKey() {
        HistoryRepository history = new HistoryRepository(database);

        assertThrows(StoreException.class, () -> history.add("nope", entry("x")));
    }
}
