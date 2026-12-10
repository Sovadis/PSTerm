package ua.kpi.trpz.psterm.testsupport;

import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import ua.kpi.trpz.psterm.server.exec.CommandClassifier;
import ua.kpi.trpz.psterm.server.exec.PathResolver;
import ua.kpi.trpz.psterm.server.exec.ShellLocator;
import ua.kpi.trpz.psterm.server.session.SessionManager;
import ua.kpi.trpz.psterm.server.store.Database;
import ua.kpi.trpz.psterm.server.store.HistoryRepository;
import ua.kpi.trpz.psterm.server.store.ProfileRepository;
import ua.kpi.trpz.psterm.server.store.SessionRecordRepository;

/** Менеджер сесій на тимчасовій базі даних для тестів. */
public final class SessionFixture implements AutoCloseable {

    public final Database database;
    public final ProfileRepository profiles;
    public final SessionRecordRepository records;
    public final HistoryRepository history;
    public final SessionManager sessions;

    public SessionFixture(Path dir) {
        database = new Database(dir.resolve("test.db"));
        profiles = new ProfileRepository(database);
        records = new SessionRecordRepository(database);
        history = new HistoryRepository(database);
        PathResolver path = PathResolver.system();
        sessions = new SessionManager(profiles, records, history, new ShellLocator(path),
                new CommandClassifier(path), StandardCharsets.UTF_8);
    }

    @Override
    public void close() {
        sessions.close();
        database.close();
    }
}
