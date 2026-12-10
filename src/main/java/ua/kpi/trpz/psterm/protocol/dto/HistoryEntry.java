package ua.kpi.trpz.psterm.protocol.dto;

/** Запис історії команд; {@code startedAt} — момент у форматі ISO-8601, {@code exitCode} може бути відсутнім. */
public record HistoryEntry(String line, Integer exitCode, String startedAt, long durationMs) {
}
