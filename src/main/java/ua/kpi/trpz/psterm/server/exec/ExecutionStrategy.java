package ua.kpi.trpz.psterm.server.exec;

import ua.kpi.trpz.psterm.server.session.OutputSink;

/** Спосіб виконання команди (Strategy): PowerShell-хост або запуск виконуваного файлу. */
public interface ExecutionStrategy {

    boolean supports(ParsedCommand command);

    /** Виконує команду, віддаючи вивід у {@code sink}; блокує потік до завершення. */
    ExecutionResult execute(ExecutionContext context, ParsedCommand command, OutputSink sink);

    /** Перериває команду, що виконується (вбиває дерево процесів); без команди нічого не робить. */
    void cancel();
}
