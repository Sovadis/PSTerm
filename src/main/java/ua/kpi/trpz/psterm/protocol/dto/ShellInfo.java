package ua.kpi.trpz.psterm.protocol.dto;

/** Знайдений PowerShell: шлях до виконуваного файлу та версія. */
public record ShellInfo(String path, String version) {
}
