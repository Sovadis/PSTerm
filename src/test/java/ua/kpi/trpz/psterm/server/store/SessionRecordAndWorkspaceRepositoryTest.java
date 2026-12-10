package ua.kpi.trpz.psterm.server.store;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.file.Path;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class SessionRecordAndWorkspaceRepositoryTest {

    @TempDir
    Path dir;

    private Database database;

    @BeforeEach
    void open() {
        database = new Database(dir.resolve("r.db"));
    }

    @AfterEach
    void close() {
        database.close();
    }

    private String queryString(String sql) {
        return database.transaction(c -> {
            try (var statement = c.createStatement(); var rs = statement.executeQuery(sql)) {
                return rs.next() ? rs.getString(1) : null;
            }
        });
    }

    @Test
    void sessionRecordLifecycle() {
        SessionRecordRepository records = new SessionRecordRepository(database);
        assertFalse(records.exists("s1"));

        records.create("s1", 1, "PowerShell 1", "C:\\start");
        records.updateCwd("s1", "C:\\next");

        assertTrue(records.exists("s1"));
        assertEquals("C:\\next", queryString("SELECT cwd FROM session_record WHERE id='s1'"));
        assertNull(queryString("SELECT closed_at FROM session_record WHERE id='s1'"));

        records.markClosed("s1");

        assertNotNull(queryString("SELECT closed_at FROM session_record WHERE id='s1'"));
    }

    @Test
    void markAllClosedClosesOnlyOpenRecords() {
        SessionRecordRepository records = new SessionRecordRepository(database);
        records.create("a", 1, "A", "C:\\");
        records.create("b", 1, "B", "C:\\");
        records.markClosed("a");
        String closedAt = queryString("SELECT closed_at FROM session_record WHERE id='a'");

        records.markAllClosed();

        assertEquals(closedAt, queryString("SELECT closed_at FROM session_record WHERE id='a'"));
        assertNotNull(queryString("SELECT closed_at FROM session_record WHERE id='b'"));
    }

    @Test
    void sessionRecordRequiresAnExistingProfile() {
        SessionRecordRepository records = new SessionRecordRepository(database);

        assertThrows(StoreException.class, () -> records.create("s", 12345, "T", "C:\\"));
    }

    @Test
    void workspaceSaveLoadAndOverwrite() {
        WorkspaceRepository workspaces = new WorkspaceRepository(database);
        assertTrue(workspaces.load("main").isEmpty());

        workspaces.save("main", "{\"tabs\":[]}");
        assertEquals("{\"tabs\":[]}", workspaces.load("main").orElseThrow());

        workspaces.save("main", "{\"tabs\":[1]}");
        workspaces.save("other", "{}");

        assertEquals("{\"tabs\":[1]}", workspaces.load("main").orElseThrow());
        assertEquals("{}", workspaces.load("other").orElseThrow());
    }

    @Test
    void workspaceKeepsUnicodeIntact() {
        WorkspaceRepository workspaces = new WorkspaceRepository(database);

        workspaces.save("ключ", "{\"title\":\"Вкладка №1\"}");

        assertEquals("{\"title\":\"Вкладка №1\"}", workspaces.load("ключ").orElseThrow());
    }
}
