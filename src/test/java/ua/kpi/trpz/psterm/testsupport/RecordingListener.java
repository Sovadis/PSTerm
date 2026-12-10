package ua.kpi.trpz.psterm.testsupport;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.BlockingQueue;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.TimeUnit;
import ua.kpi.trpz.psterm.protocol.dto.OutputChunk;
import ua.kpi.trpz.psterm.protocol.dto.StreamKind;
import ua.kpi.trpz.psterm.server.session.SessionListener;

/** Збирає події сесії і дає дочекатися завершення команди. */
public final class RecordingListener implements SessionListener {

    public record Finished(long commandId, int exitCode, String cwd, long durationMs) {
    }

    public record Restart(String cwd, String reason) {
    }

    public final List<OutputChunk> output = new ArrayList<>();
    public final BlockingQueue<Finished> finished = new LinkedBlockingQueue<>();
    public final BlockingQueue<Restart> restarts = new LinkedBlockingQueue<>();
    public final BlockingQueue<String> closed = new LinkedBlockingQueue<>();

    @Override
    public synchronized void onOutput(String sessionId, OutputChunk chunk) {
        output.add(chunk);
    }

    @Override
    public void onCommandFinished(String sessionId, long commandId, int exitCode, String cwd, long durationMs) {
        finished.add(new Finished(commandId, exitCode, cwd, durationMs));
    }

    @Override
    public void onHostRestarted(String sessionId, String cwd, String reason) {
        restarts.add(new Restart(cwd, reason));
    }

    @Override
    public void onSessionClosed(String sessionId, String reason) {
        closed.add(reason);
    }

    public Finished awaitFinished(long seconds) throws InterruptedException {
        Finished result = finished.poll(seconds, TimeUnit.SECONDS);
        if (result == null) {
            throw new AssertionError("Команда не завершилася за " + seconds + " с; вивід: " + text(StreamKind.STDOUT));
        }
        return result;
    }

    public synchronized String text(StreamKind stream) {
        StringBuilder text = new StringBuilder();
        output.stream().filter(chunk -> chunk.stream() == stream).forEach(chunk -> text.append(chunk.text()));
        return text.toString();
    }

    public synchronized void clear() {
        output.clear();
    }
}
