package ua.kpi.trpz.psterm.protocol.dto;

/** Збережена розкладка робочого простору; {@code layoutJson} дорівнює {@code null}, якщо її ще не збережено. */
public record WorkspaceDto(String name, String layoutJson) {
}
