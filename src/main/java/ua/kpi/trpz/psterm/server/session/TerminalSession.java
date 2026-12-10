package ua.kpi.trpz.psterm.server.session;

import java.io.IOException;
import java.nio.file.Path;
import java.time.Instant;
import java.util.List;
import java.util.NoSuchElementException;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.RejectedExecutionException;
import java.util.concurrent.atomic.AtomicLong;
import java.util.function.Consumer;
import ua.kpi.trpz.psterm.protocol.dto.HistoryEntry;
import ua.kpi.trpz.psterm.protocol.dto.OutputChunk;
import ua.kpi.trpz.psterm.protocol.dto.Responses;
import ua.kpi.trpz.psterm.protocol.dto.SessionInfo;
import ua.kpi.trpz.psterm.protocol.dto.StreamKind;
import ua.kpi.trpz.psterm.server.exec.EmptyCommand;
import ua.kpi.trpz.psterm.server.exec.ExecutableStrategy;
import ua.kpi.trpz.psterm.server.exec.ExecutionContext;
import ua.kpi.trpz.psterm.server.exec.ExecutionResult;
import ua.kpi.trpz.psterm.server.exec.ExecutionStrategy;
import ua.kpi.trpz.psterm.server.exec.ExecutionStrategyRegistry;
import ua.kpi.trpz.psterm.server.exec.ParsedCommand;
import ua.kpi.trpz.psterm.server.exec.PowerShellStrategy;
import ua.kpi.trpz.psterm.server.store.StoreException;

/**
 * Сесія терміналу: довгоживучий PowerShell-хост, буфер виводу, історія та підписники.
 * Одночасно виконується не більше однієї команди.
 */
public final class TerminalSession {

    private static final System.Logger LOG = System.getLogger(TerminalSession.class.getName());
    private static final String HOST_RESTARTED_NOTICE = "[хост перезапущено, змінні скинуто]\n";

    private final String id;
    private final String title;
    private final SessionEnvironment environment;
    private final PowerShellStrategy powerShell;
    private final ExecutionStrategyRegistry strategies;
    private final ScrollbackBuffer scrollback = new ScrollbackBuffer();
    private final CopyOnWriteArrayList<SessionListener> listeners = new CopyOnWriteArrayList<>();
    private final Object emitLock = new Object();
    private final AtomicLong commandIds = new AtomicLong();
    private long seq;
    private boolean closed;
    private volatile boolean running;
    private volatile ExecutionStrategy currentStrategy;
    private volatile Path cwd;
    private volatile Instant lastActivity = Instant.now();

    public TerminalSession(String id, String title, String shellPath, Path cwd, SessionEnvironment environment) {
        this.id = id;
        this.title = title;
        this.cwd = cwd;
        this.environment = environment;
        this.powerShell = new PowerShellStrategy(shellPath, this::onHostRestarted);
        this.strategies = new ExecutionStrategyRegistry(
                List.of(new ExecutableStrategy(environment.consoleCharset()), powerShell));
    }

    public String id() {
        return id;
    }

    public Path cwd() {
        return cwd;
    }

    public boolean running() {
        return running;
    }

    public SessionInfo info() {
        return new SessionInfo(id, title, cwd.toString(), running, lastActivity.toString());
    }

    /** Запускає PowerShell-хост і чекає на його готовність. */
    public void start() throws IOException {
        cwd = powerShell.start(cwd);
    }

    /**
     * Ставить команду на виконання і повертає одразу; вивід надходить підписникам.
     *
     * @throws BusyException якщо попередня команда ще виконується
     */
    public Responses.Execute execute(String line) {
        synchronized (this) {
            if (closed) {
                throw new NoSuchElementException("Сесію закрито");
            }
            if (running) {
                throw new BusyException("У сесії вже виконується команда");
            }
            running = true;
        }
        try {
            ParsedCommand command = environment.classifier().classify(line, cwd);
            long commandId = commandIds.incrementAndGet();
            environment.executor().execute(() -> run(commandId, line, command));
            return new Responses.Execute(commandId, command.kind());
        } catch (RuntimeException e) {
            running = false;
            throw e instanceof RejectedExecutionException
                    ? new IllegalStateException("Забагато одночасних команд", e) : e;
        }
    }

    /** Скасовує команду, що виконується; якщо її немає — нічого не робить. */
    public void cancel() {
        ExecutionStrategy strategy = currentStrategy;
        if (strategy != null) {
            strategy.cancel();
        }
    }

    /** Додає підписника і повертає буфер виводу для відтворення (атомарно щодо нового виводу). */
    public List<OutputChunk> attach(SessionListener listener) {
        synchronized (emitLock) {
            listeners.addIfAbsent(listener);
            return scrollback.snapshot();
        }
    }

    public void detach(SessionListener listener) {
        listeners.remove(listener);
    }

    /** Закриває сесію: скасовує команду, зупиняє хост, сповіщає підписників. */
    public void close(String reason) {
        synchronized (this) {
            if (closed) {
                return;
            }
            closed = true;
        }
        cancel();
        powerShell.close();
        try {
            environment.records().markClosed(id);
        } catch (StoreException e) {
            LOG.log(System.Logger.Level.WARNING, "Не вдалося позначити сесію закритою", e);
        }
        synchronized (emitLock) {
            notifyListeners(listener -> listener.onSessionClosed(id, reason));
            listeners.clear();
        }
    }

    private void run(long commandId, String line, ParsedCommand command) {
        Instant startedAt = Instant.now();
        long startNanos = System.nanoTime();
        ExecutionResult result = new ExecutionResult(0, cwd);
        if (!(command instanceof EmptyCommand)) {
            ExecutionStrategy strategy = strategies.select(command);
            currentStrategy = strategy;
            try {
                result = strategy.execute(new ExecutionContext(cwd), command, this::emit);
            } catch (RuntimeException e) {
                LOG.log(System.Logger.Level.ERROR, "Помилка виконання команди", e);
                emit(StreamKind.STDERR, "Внутрішня помилка: " + e + "\n");
                result = new ExecutionResult(-1, cwd);
            } finally {
                currentStrategy = null;
            }
        }
        long durationMs = (System.nanoTime() - startNanos) / 1_000_000;
        cwd = result.cwd();
        if (!(command instanceof EmptyCommand)) {
            persist(line, result, startedAt, durationMs);
        }
        lastActivity = Instant.now();
        running = false;
        ExecutionResult finished = result;
        synchronized (emitLock) {
            notifyListeners(listener ->
                    listener.onCommandFinished(id, commandId, finished.exitCode(), finished.cwd().toString(), durationMs));
        }
    }

    private void persist(String line, ExecutionResult result, Instant startedAt, long durationMs) {
        try {
            environment.history().add(id, new HistoryEntry(line, result.exitCode(), startedAt.toString(), durationMs));
            environment.records().updateCwd(id, result.cwd().toString());
        } catch (StoreException e) {
            LOG.log(System.Logger.Level.WARNING, "Не вдалося зберегти історію команди", e);
        }
    }

    private void emit(StreamKind stream, String text) {
        synchronized (emitLock) {
            OutputChunk chunk = new OutputChunk(++seq, stream, text);
            scrollback.append(chunk);
            notifyListeners(listener -> listener.onOutput(id, chunk));
        }
    }

    private void onHostRestarted(Path newCwd, String reason) {
        cwd = newCwd;
        emit(StreamKind.INFO, HOST_RESTARTED_NOTICE);
        synchronized (emitLock) {
            notifyListeners(listener -> listener.onHostRestarted(id, newCwd.toString(), reason));
        }
    }

    private void notifyListeners(Consumer<SessionListener> action) {
        for (SessionListener listener : listeners) {
            try {
                action.accept(listener);
            } catch (RuntimeException e) {
                LOG.log(System.Logger.Level.WARNING, "Помилка підписника сесії", e);
            }
        }
    }
}
