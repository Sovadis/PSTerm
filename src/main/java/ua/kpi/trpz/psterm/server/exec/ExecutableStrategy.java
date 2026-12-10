package ua.kpi.trpz.psterm.server.exec;

import java.io.IOException;
import java.nio.charset.Charset;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import ua.kpi.trpz.psterm.protocol.dto.StreamKind;
import ua.kpi.trpz.psterm.server.session.OutputSink;

/** Запускає виконувані файли напряму; stdout і stderr віддає окремо й потоково. */
public final class ExecutableStrategy implements ExecutionStrategy {

    private final Charset outputCharset;
    private volatile Process process;

    /** @param outputCharset кодування, у якому консольні програми пишуть вивід (OEM-сторінка консолі) */
    public ExecutableStrategy(Charset outputCharset) {
        this.outputCharset = outputCharset;
    }

    @Override
    public boolean supports(ParsedCommand command) {
        return command instanceof ExecutableCommand;
    }

    @Override
    public ExecutionResult execute(ExecutionContext context, ParsedCommand command, OutputSink sink) {
        ExecutableCommand executable = (ExecutableCommand) command;
        List<String> commandLine = new ArrayList<>();
        commandLine.add(executable.executable().toString());
        commandLine.addAll(executable.args());
        ProcessBuilder builder = new ProcessBuilder(commandLine).directory(context.cwd().toFile());
        Process started;
        try {
            started = builder.start();
        } catch (IOException e) {
            sink.accept(StreamKind.STDERR, "Не вдалося запустити " + executable.executable() + ": " + e.getMessage() + "\n");
            return new ExecutionResult(-1, context.cwd());
        }
        process = started;
        try {
            started.getOutputStream().close();
            Thread stdout = pump("exe-stdout", started, StreamKind.STDOUT, sink);
            Thread stderr = pump("exe-stderr", started, StreamKind.STDERR, sink);
            int exitCode = started.waitFor();
            stdout.join();
            stderr.join();
            return new ExecutionResult(exitCode, context.cwd());
        } catch (IOException e) {
            return new ExecutionResult(-1, context.cwd());
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            ProcessTreeKiller.kill(started.toHandle());
            return new ExecutionResult(-1, context.cwd());
        } finally {
            process = null;
        }
    }

    @Override
    public void cancel() {
        Process current = process;
        if (current != null) {
            ProcessTreeKiller.kill(current.toHandle());
        }
    }

    private Thread pump(String name, Process started, StreamKind stream, OutputSink sink) {
        var in = stream == StreamKind.STDOUT ? started.getInputStream() : started.getErrorStream();
        return Thread.ofPlatform().daemon().name(name)
                .start(new StreamPump(in, outputCharset, text -> sink.accept(stream, text), null));
    }

    /** Кодування консолі Windows (OEM) або UTF-8, якщо визначити його не вдалося. */
    public static Charset consoleCharset() {
        try {
            Process chcp = new ProcessBuilder("cmd", "/c", "chcp").redirectErrorStream(true).start();
            String output = new String(chcp.getInputStream().readAllBytes(), StandardCharsets.US_ASCII);
            chcp.waitFor();
            String digits = output.replaceAll("\\D+", "");
            return Charset.forName("cp" + digits);
        } catch (IOException | RuntimeException e) {
            return StandardCharsets.UTF_8;
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            return StandardCharsets.UTF_8;
        }
    }
}
