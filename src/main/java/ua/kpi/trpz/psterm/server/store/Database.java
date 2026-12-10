package ua.kpi.trpz.psterm.server.store;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.List;

/** Єдине з'єднання SQLite (WAL) з міграціями за {@code schema_version}; доступ серіалізовано. */
public final class Database implements AutoCloseable {

    /** Міграції за порядком: індекс + 1 дорівнює номеру версії схеми. */
    private static final List<String> MIGRATIONS = List.of("db/V1__init.sql");

    /** Робота над з'єднанням у межах однієї транзакції. */
    @FunctionalInterface
    public interface Work<T> {
        T apply(Connection connection) throws SQLException;
    }

    private final Connection connection;

    public Database(Path file) {
        try {
            connection = DriverManager.getConnection("jdbc:sqlite:" + file.toAbsolutePath());
            try (Statement statement = connection.createStatement()) {
                statement.execute("PRAGMA journal_mode=WAL");
                statement.execute("PRAGMA foreign_keys=ON");
                statement.execute("PRAGMA busy_timeout=5000");
            }
            migrate();
        } catch (SQLException | IOException e) {
            throw new StoreException("Не вдалося відкрити базу даних " + file, e);
        }
    }

    /** Виконує роботу в транзакції: фіксує при успіху, відкочує при помилці. */
    public synchronized <T> T transaction(Work<T> work) {
        try {
            connection.setAutoCommit(false);
            try {
                T result = work.apply(connection);
                connection.commit();
                return result;
            } catch (SQLException | RuntimeException e) {
                connection.rollback();
                throw e;
            } finally {
                connection.setAutoCommit(true);
            }
        } catch (SQLException e) {
            throw new StoreException("Помилка SQL: " + e.getMessage(), e);
        }
    }

    @Override
    public synchronized void close() {
        try {
            connection.close();
        } catch (SQLException e) {
            throw new StoreException("Не вдалося закрити базу даних", e);
        }
    }

    private void migrate() throws SQLException, IOException {
        try (Statement statement = connection.createStatement()) {
            statement.execute("CREATE TABLE IF NOT EXISTS schema_version (version INTEGER NOT NULL)");
            int current;
            try (ResultSet rs = statement.executeQuery("SELECT COALESCE(MAX(version), 0) FROM schema_version")) {
                rs.next();
                current = rs.getInt(1);
            }
            for (int version = current + 1; version <= MIGRATIONS.size(); version++) {
                apply(statement, MIGRATIONS.get(version - 1));
                statement.execute("INSERT INTO schema_version (version) VALUES (" + version + ")");
            }
        }
    }

    /** Виконує сценарій міграції; інструкції розділено символом «;» (у сценаріях його немає в літералах). */
    private void apply(Statement statement, String resource) throws SQLException, IOException {
        String script;
        try (InputStream in = Database.class.getClassLoader().getResourceAsStream(resource)) {
            if (in == null) {
                throw new IOException("Не знайдено ресурс " + resource);
            }
            script = new String(in.readAllBytes(), StandardCharsets.UTF_8);
        }
        connection.setAutoCommit(false);
        try {
            for (String sql : script.split(";")) {
                if (!sql.isBlank()) {
                    statement.execute(sql);
                }
            }
            connection.commit();
        } catch (SQLException e) {
            connection.rollback();
            throw e;
        } finally {
            connection.setAutoCommit(true);
        }
    }
}
