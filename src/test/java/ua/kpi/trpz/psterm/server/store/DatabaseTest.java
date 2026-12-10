package ua.kpi.trpz.psterm.server.store;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.file.Path;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import ua.kpi.trpz.psterm.protocol.dto.ProfileDto;

class DatabaseTest {

    @TempDir
    Path dir;

    @Test
    void migrationCreatesAllTables() {
        try (Database database = new Database(dir.resolve("a.db"))) {
            List<String> tables = database.transaction(c -> {
                try (Statement s = c.createStatement();
                     var rs = s.executeQuery("SELECT name FROM sqlite_master WHERE type='table' ORDER BY name")) {
                    List<String> names = new ArrayList<>();
                    while (rs.next()) {
                        names.add(rs.getString(1));
                    }
                    return names;
                }
            });

            assertTrue(tables.containsAll(List.of("profile", "syntax_color", "session_record", "command_history",
                    "workspace", "schema_version")), tables.toString());
        }
    }

    @Test
    void defaultProfileMatchesTheSpecification() {
        try (Database database = new Database(dir.resolve("a.db"))) {
            ProfileDto profile = new ProfileRepository(database).getDefault();

            assertEquals("Default", profile.name());
            assertEquals("light", profile.theme());
            assertEquals("Consolas", profile.fontFamily());
            assertEquals(14, profile.fontSize());
            assertEquals(0xFFFFFF, profile.backgroundRgb());
            assertEquals(1100, profile.windowWidth());
            assertEquals(700, profile.windowHeight());
            assertTrue(profile.isDefault());
            assertEquals(10, profile.syntaxColors().size());
            assertEquals(0x0000CC, profile.syntaxColors().get("COMMAND"));
            assertEquals(0x00796B, profile.syntaxColors().get("PATH"));
        }
    }

    @Test
    void reopeningDoesNotRepeatMigrations() {
        new Database(dir.resolve("a.db")).close();

        try (Database database = new Database(dir.resolve("a.db"))) {
            assertEquals(1, new ProfileRepository(database).list().size());
        }
    }

    @Test
    void journalModeIsWalAndForeignKeysAreOn() {
        try (Database database = new Database(dir.resolve("a.db"))) {
            String mode = database.transaction(c -> {
                try (Statement s = c.createStatement(); var rs = s.executeQuery("PRAGMA journal_mode")) {
                    return rs.getString(1);
                }
            });
            int foreignKeys = database.transaction(c -> {
                try (Statement s = c.createStatement(); var rs = s.executeQuery("PRAGMA foreign_keys")) {
                    return rs.getInt(1);
                }
            });

            assertEquals("wal", mode);
            assertEquals(1, foreignKeys);
        }
    }

    @Test
    void failedTransactionIsRolledBack() {
        try (Database database = new Database(dir.resolve("a.db"))) {
            assertThrows(StoreException.class, () -> database.transaction(c -> {
                try (Statement s = c.createStatement()) {
                    s.executeUpdate("INSERT INTO workspace (name, layout_json, updated_at) VALUES ('w', '{}', 'now')");
                }
                throw new SQLException("boom");
            }));

            assertTrue(new WorkspaceRepository(database).load("w").isEmpty());
        }
    }
}
