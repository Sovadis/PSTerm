package ua.kpi.trpz.psterm.protocol.dto;

/** Короткий опис живої сесії; {@code lastActivity} — момент у форматі ISO-8601. */
public record SessionInfo(String id, String title, String cwd, boolean running, String lastActivity) {
}
