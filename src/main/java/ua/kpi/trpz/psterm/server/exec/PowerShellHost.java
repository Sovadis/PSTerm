package ua.kpi.trpz.psterm.server.exec;

import java.io.IOException;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.InvalidPathException;
import java.nio.file.Path;
import java.util.Base64;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.atomic.AtomicLong;
import java.util.function.Consumer;
import ua.kpi.trpz.psterm.protocol.dto.StreamKind;
import ua.kpi.trpz.psterm.server.session.OutputSink;

/**
 * Довгоживучий процес PowerShell, що виконує команди зі стандартного входу.
 * Кожну команду надсилають одним рядком (base64 від UTF-16LE), а завершення визначають за двома маркерами:
 * у stdout (з кодом завершення і каталогом) та в stderr — так порядок виводу двох потоків не губиться.
 */
final class PowerShellHost {

    /** Підсумок команди: код завершення і каталог після неї. */
    record Result(int exitCode, Path cwd) {
    }

    private static final String WRAPPER = "$global:LASTEXITCODE=0; $Error.Clear(); $global:__psterm_ok=$true; "
            + "try { . ([scriptblock]::Create([Text.Encoding]::Unicode.GetString([Convert]::FromBase64String('%s')))) | Out-Default; "
            + "$global:__psterm_ok=$? } catch { $global:__psterm_ok=$false; "
            + "$global:__psterm_msg = if (($_.Exception -is [System.Management.Automation.MethodInvocationException]) "
            + "-and ($_.Exception.InnerException -is [System.Management.Automation.ParseException])) "
            + "{ $_.Exception.InnerException.Message } else { [string]$_ }; "
            + "[Console]::Error.WriteLine($global:__psterm_msg.TrimEnd()) }; "
            + "$global:__psterm_rc=$(if ($global:LASTEXITCODE) { [int]$global:LASTEXITCODE } "
            + "elseif ($global:__psterm_ok -and $Error.Count -eq 0) { 0 } else { 1 }); "
            + "[Console]::Out.WriteLine('<<PSTERM-END:%d:'+$global:__psterm_rc+':'+(Get-Location).Path+'>>'); "
            + "[Console]::Error.WriteLine('<<PSTERM-END:%d>>')";
    private static final String INIT = "[Console]::OutputEncoding=[Text.Encoding]::UTF8; "
            + "$OutputEncoding=[Text.Encoding]::UTF8; Set-Location -LiteralPath '%s'";

    /** Команда, що очікує завершення: збирає обидва маркери. */
    private static final class Pending {
        final long id;
        final OutputSink sink;
        final CompletableFuture<Result> stdoutMarker = new CompletableFuture<>();
        final CompletableFuture<Void> stderrMarker = new CompletableFuture<>();

        Pending(long id, OutputSink sink) {
            this.id = id;
            this.sink = sink;
        }

        void fail(HostTerminatedException cause) {
            stdoutMarker.completeExceptionally(cause);
            stderrMarker.completeExceptionally(cause);
        }
    }

    private final String shellPath;
    private final AtomicLong commandIds = new AtomicLong();
    private Process process;
    private OutputStream stdin;
    private Consumer<PowerShellHost> exitListener = host -> { };
    private volatile Pending pending;
    private volatile boolean killRequested;
    private volatile Path cwd;

    PowerShellHost(String shellPath) {
        this.shellPath = shellPath;
    }

    /** Викликається, коли процес завершився не через {@link #kill()}. */
    void setExitListener(Consumer<PowerShellHost> listener) {
        this.exitListener = listener;
    }

    /** Запускає процес і чекає готовності; {@link #cwd()} після цього — фактичний початковий каталог. */
    void start(Path startDir) throws IOException {
        Path directory = Files.isDirectory(startDir) ? startDir : Path.of(System.getProperty("user.home"));
        ProcessBuilder builder = new ProcessBuilder(List.of(shellPath, "-NoLogo", "-NoProfile", "-NonInteractive",
                "-ExecutionPolicy", "Bypass", "-Command", "-"));
        builder.directory(directory.toFile());
        process = builder.start();
        stdin = process.getOutputStream();
        Thread stdout = pump("ps-stdout", new StreamPump(process.getInputStream(), StandardCharsets.UTF_8,
                text -> forward(StreamKind.STDOUT, text), this::onStdoutMarker));
        Thread stderr = pump("ps-stderr", new StreamPump(process.getErrorStream(), StandardCharsets.UTF_8,
                text -> forward(StreamKind.STDERR, text), this::onStderrMarker));
        Thread.ofPlatform().daemon().name("ps-watcher").start(() -> watch(stdout, stderr));
        try {
            cwd = run(INIT.formatted(directory.toAbsolutePath().toString().replace("'", "''")), (stream, text) -> { }).cwd();
        } catch (HostTerminatedException e) {
            throw new IOException("PowerShell завершився під час запуску", e);
        }
    }

    Path cwd() {
        return cwd;
    }

    boolean isAlive() {
        return process != null && process.isAlive();
    }

    /** Виконує команду і чекає на обидва маркери; вивід віддає в {@code sink}. */
    Result run(String text, OutputSink sink) throws HostTerminatedException {
        long id = commandIds.incrementAndGet();
        Pending command = new Pending(id, sink);
        pending = command;
        String encoded = Base64.getEncoder().encodeToString(text.getBytes(StandardCharsets.UTF_16LE));
        try {
            stdin.write((WRAPPER.formatted(encoded, id, id) + "\n").getBytes(StandardCharsets.US_ASCII));
            stdin.flush();
        } catch (IOException e) {
            pending = null;
            throw new HostTerminatedException("Не вдалося надіслати команду: " + e.getMessage());
        }
        if (!process.isAlive()) {
            command.fail(new HostTerminatedException("PowerShell завершився"));
        }
        try {
            command.stderrMarker.get();
            return command.stdoutMarker.get();
        } catch (ExecutionException e) {
            throw (HostTerminatedException) e.getCause();
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new HostTerminatedException("Очікування перервано");
        } finally {
            pending = null;
        }
    }

    /** Вбиває процес разом із нащадками. */
    void kill() {
        killRequested = true;
        if (process != null) {
            ProcessTreeKiller.kill(process.toHandle());
        }
    }

    private static Thread pump(String name, StreamPump pump) {
        return Thread.ofPlatform().daemon().name(name).start(pump);
    }

    private void forward(StreamKind stream, String text) {
        Pending command = pending;
        if (command != null) {
            command.sink.accept(stream, text);
        }
    }

    private void onStdoutMarker(String body) {
        String[] parts = body.split(":", 3);
        Pending command = pending;
        if (command != null && parts.length == 3 && parts[0].equals(Long.toString(command.id))) {
            command.stdoutMarker.complete(new Result(Integer.parseInt(parts[1]), parseCwd(parts[2])));
        }
    }

    /** Каталог поза файловою системою (наприклад, HKLM:\) не змінює поточний каталог сесії. */
    private Path parseCwd(String text) {
        try {
            return Path.of(text);
        } catch (InvalidPathException e) {
            return cwd;
        }
    }

    private void onStderrMarker(String body) {
        Pending command = pending;
        if (command != null && body.equals(Long.toString(command.id))) {
            command.stderrMarker.complete(null);
        }
    }

    private void watch(Thread stdout, Thread stderr) {
        try {
            process.waitFor();
            stdout.join(1000);
            stderr.join(1000);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
        Pending command = pending;
        if (command != null) {
            command.fail(new HostTerminatedException("PowerShell завершився (код " + process.exitValue() + ")"));
        }
        if (!killRequested) {
            exitListener.accept(this);
        }
    }
}
