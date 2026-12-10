package ua.kpi.trpz.psterm.server.exec;

import java.io.IOException;
import java.nio.file.Path;
import ua.kpi.trpz.psterm.protocol.dto.StreamKind;
import ua.kpi.trpz.psterm.server.session.OutputSink;

/**
 * Виконує команди в довгоживучому PowerShell-хості сесії.
 * Скасування вбиває хост; після скасування чи несподіваного завершення процесу
 * піднімається новий хост у тому самому каталозі, а слухач отримує сповіщення.
 */
public final class PowerShellStrategy implements ExecutionStrategy {

    public static final String REASON_CANCELLED = "cancelled";
    public static final String REASON_HOST_EXITED = "host-exited";

    private final String shellPath;
    private final HostRestartListener restartListener;
    private final Object lock = new Object();
    private PowerShellHost host;
    private Path lastCwd;
    private boolean busy;
    private boolean cancelRequested;
    private boolean closed;

    public PowerShellStrategy(String shellPath, HostRestartListener restartListener) {
        this.shellPath = shellPath;
        this.restartListener = restartListener;
    }

    /** Запускає хост у {@code cwd} і повертає каталог, у якому він фактично опинився. */
    public Path start(Path cwd) throws IOException {
        synchronized (lock) {
            host = launch(cwd);
            lastCwd = host.cwd();
            return lastCwd;
        }
    }

    @Override
    public boolean supports(ParsedCommand command) {
        return command instanceof PowerShellCommand;
    }

    @Override
    public ExecutionResult execute(ExecutionContext context, ParsedCommand command, OutputSink sink) {
        PowerShellHost current;
        synchronized (lock) {
            busy = true;
            cancelRequested = false;
            try {
                if (host == null || !host.isAlive()) {
                    host = launch(context.cwd());
                    lastCwd = host.cwd();
                }
            } catch (IOException e) {
                busy = false;
                sink.accept(StreamKind.STDERR, "Не вдалося запустити PowerShell: " + e.getMessage() + "\n");
                return new ExecutionResult(-1, context.cwd());
            }
            current = host;
        }
        try {
            PowerShellHost.Result result = current.run(((PowerShellCommand) command).text(), sink);
            synchronized (lock) {
                lastCwd = result.cwd();
            }
            return new ExecutionResult(result.exitCode(), result.cwd());
        } catch (HostTerminatedException e) {
            return new ExecutionResult(-1, restart());
        } finally {
            synchronized (lock) {
                busy = false;
            }
        }
    }

    @Override
    public void cancel() {
        PowerShellHost current;
        synchronized (lock) {
            if (!busy || host == null) {
                return;
            }
            cancelRequested = true;
            current = host;
        }
        current.kill();
    }

    /** Зупиняє хост назавжди (сесію закрито). */
    public void close() {
        PowerShellHost current;
        synchronized (lock) {
            closed = true;
            current = host;
        }
        if (current != null) {
            current.kill();
        }
    }

    private PowerShellHost launch(Path cwd) throws IOException {
        PowerShellHost created = new PowerShellHost(shellPath);
        created.setExitListener(this::onHostExit);
        created.start(cwd);
        return created;
    }

    private void onHostExit(PowerShellHost exited) {
        synchronized (lock) {
            if (busy || closed || exited != host) {
                return;
            }
        }
        restart();
    }

    /** Піднімає новий хост у останньому відомому каталозі й сповіщає слухача; повертає фактичний каталог. */
    private Path restart() {
        Path cwd;
        String reason;
        synchronized (lock) {
            if (closed) {
                return lastCwd;
            }
            reason = cancelRequested ? REASON_CANCELLED : REASON_HOST_EXITED;
            cancelRequested = false;
            try {
                host = launch(lastCwd);
                lastCwd = host.cwd();
            } catch (IOException e) {
                host = null;
            }
            cwd = lastCwd;
        }
        restartListener.hostRestarted(cwd, reason);
        return cwd;
    }
}
