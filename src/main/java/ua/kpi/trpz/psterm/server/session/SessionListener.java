package ua.kpi.trpz.psterm.server.session;

import ua.kpi.trpz.psterm.protocol.dto.OutputChunk;

/** Підписник подій сесії (Observer); один підписник може слухати кілька сесій. */
public interface SessionListener {

    void onOutput(String sessionId, OutputChunk chunk);

    void onCommandFinished(String sessionId, long commandId, int exitCode, String cwd, long durationMs);

    void onHostRestarted(String sessionId, String cwd, String reason);

    void onSessionClosed(String sessionId, String reason);
}
