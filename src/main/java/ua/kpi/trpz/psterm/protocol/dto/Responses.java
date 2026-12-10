package ua.kpi.trpz.psterm.protocol.dto;

import java.util.List;

/** Корисні навантаження відповідей сервера. */
public final class Responses {

    private Responses() {
    }

    public record Hello(String serverVersion, ShellInfo shell, String dataDir) {
    }

    public record CreateSession(String sessionId, String cwd, String title) {
    }

    public record Attach(String cwd, boolean running, List<OutputChunk> replay) {
    }

    public record SessionList(List<SessionInfo> sessions) {
    }

    public record Execute(long commandId, CommandKind kind) {
    }

    public record History(List<HistoryEntry> entries) {
    }

    public record ProfileList(List<ProfileDto> profiles) {
    }

    public record Ping(long time) {
    }
}
