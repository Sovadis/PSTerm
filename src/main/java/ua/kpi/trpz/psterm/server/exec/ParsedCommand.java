package ua.kpi.trpz.psterm.server.exec;

import ua.kpi.trpz.psterm.protocol.dto.CommandKind;

/** Результат класифікації рядка введення. */
public sealed interface ParsedCommand permits EmptyCommand, PowerShellCommand, ExecutableCommand {

    CommandKind kind();
}
