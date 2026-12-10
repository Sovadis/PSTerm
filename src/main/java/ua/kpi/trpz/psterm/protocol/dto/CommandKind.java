package ua.kpi.trpz.psterm.protocol.dto;

/** Вид розібраної команди, що повертається у відповіді на {@code session.execute}. */
public enum CommandKind {
    POWERSHELL,
    EXECUTABLE,
    EMPTY
}
