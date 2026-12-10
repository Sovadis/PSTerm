package ua.kpi.trpz.psterm.server.session;

import java.io.IOException;
import java.nio.charset.Charset;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.InvalidPathException;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.NoSuchElementException;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.SynchronousQueue;
import java.util.concurrent.ThreadPoolExecutor;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import ua.kpi.trpz.psterm.protocol.ProtocolException;
import ua.kpi.trpz.psterm.protocol.dto.ProfileDto;
import ua.kpi.trpz.psterm.protocol.dto.SessionInfo;
import ua.kpi.trpz.psterm.protocol.dto.ShellInfo;
import ua.kpi.trpz.psterm.server.exec.CommandClassifier;
import ua.kpi.trpz.psterm.server.exec.ShellLocator;
import ua.kpi.trpz.psterm.server.store.HistoryRepository;
import ua.kpi.trpz.psterm.server.store.ProfileRepository;
import ua.kpi.trpz.psterm.server.store.SessionRecordRepository;

/** Створює, шукає і закриває сесії; кількість сесій (і потоків виконання команд) обмежена. */
public final class SessionManager implements AutoCloseable {

    public static final int MAX_SESSIONS = 32;

    private final ProfileRepository profiles;
    private final SessionRecordRepository records;
    private final ShellLocator shellLocator;
    private final SessionEnvironment environment;
    private final ThreadPoolExecutor executor;
    private final Map<String, TerminalSession> sessions = new LinkedHashMap<>();
    private final AtomicInteger slots = new AtomicInteger();
    private final AtomicInteger titleCounter = new AtomicInteger();

    public SessionManager(ProfileRepository profiles, SessionRecordRepository records, HistoryRepository history,
                          ShellLocator shellLocator, CommandClassifier classifier, Charset consoleCharset) {
        this.profiles = profiles;
        this.records = records;
        this.shellLocator = shellLocator;
        this.executor = new ThreadPoolExecutor(0, MAX_SESSIONS, 60, TimeUnit.SECONDS, new SynchronousQueue<>(),
                runnable -> Thread.ofPlatform().daemon().name("session-command").unstarted(runnable));
        this.environment = new SessionEnvironment(classifier, consoleCharset, history, records, executor);
        records.markAllClosed();
    }

    /** Створює сесію у каталозі {@code cwd} (або каталозі профілю, або домашньому) і чекає, поки хост готовий. */
    public TerminalSession create(Long profileId, String cwd) throws IOException {
        ProfileDto profile = profileId == null ? profiles.getDefault()
                : profiles.get(profileId).orElseThrow(() -> new NoSuchElementException("Профіль не знайдено: " + profileId));
        if (slots.incrementAndGet() > MAX_SESSIONS) {
            slots.decrementAndGet();
            throw ProtocolException.invalidArgument("Досягнуто ліміт сесій: " + MAX_SESSIONS);
        }
        String id = UUID.randomUUID().toString();
        try {
            ShellInfo shell = shellLocator.locate(profile.shellPath());
            Path startDir = firstDirectory(cwd, profile.startDir());
            String title = "PowerShell " + titleCounter.incrementAndGet();
            records.create(id, profile.id(), title, startDir.toString());
            TerminalSession session = new TerminalSession(id, title, shell.path(), startDir, environment);
            try {
                session.start();
            } catch (IOException e) {
                records.markClosed(id);
                throw e;
            }
            synchronized (sessions) {
                sessions.put(id, session);
            }
            return session;
        } catch (IOException | RuntimeException e) {
            slots.decrementAndGet();
            throw e;
        }
    }

    public Optional<TerminalSession> find(String id) {
        synchronized (sessions) {
            return Optional.ofNullable(sessions.get(id));
        }
    }

    public List<SessionInfo> list() {
        synchronized (sessions) {
            return sessions.values().stream().map(TerminalSession::info).toList();
        }
    }

    /** Закриває сесію; {@code false}, якщо такої немає. */
    public boolean close(String id, String reason) {
        TerminalSession session;
        synchronized (sessions) {
            session = sessions.remove(id);
        }
        if (session == null) {
            return false;
        }
        session.close(reason);
        slots.decrementAndGet();
        return true;
    }

    /** PowerShell, який буде використано за замовчуванням; порожні значення, якщо його не знайдено. */
    public ShellInfo defaultShell() {
        try {
            return shellLocator.locate(profiles.getDefault().shellPath());
        } catch (IllegalStateException e) {
            return new ShellInfo("", "");
        }
    }

    @Override
    public void close() {
        List<String> ids;
        synchronized (sessions) {
            ids = new ArrayList<>(sessions.keySet());
        }
        ids.forEach(id -> close(id, "server-stopped"));
        executor.shutdownNow();
    }

    private static Path firstDirectory(String... candidates) {
        for (String candidate : candidates) {
            if (candidate != null && !candidate.isBlank()) {
                try {
                    Path path = Path.of(candidate);
                    if (Files.isDirectory(path)) {
                        return path;
                    }
                } catch (InvalidPathException ignored) {
                    // непридатний шлях замінюємо наступним кандидатом
                }
            }
        }
        return Path.of(System.getProperty("user.home"));
    }
}
