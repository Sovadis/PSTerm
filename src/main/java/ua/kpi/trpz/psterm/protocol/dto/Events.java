package ua.kpi.trpz.psterm.protocol.dto;

/** Корисні навантаження подій, які сервер надсилає клієнтам. */
public final class Events {

    private Events() {
    }

    public record Output(String sessionId, long seq, StreamKind stream, String text) {
    }

    public record CommandFinished(String sessionId, long commandId, int exitCode, String cwd, long durationMs) {
    }

    public record SessionClosed(String sessionId, String reason) {
    }

    public record HostRestarted(String sessionId, String cwd, String reason) {
    }
}
