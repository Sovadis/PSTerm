package ua.kpi.trpz.psterm.server.exec;

import ua.kpi.trpz.psterm.protocol.dto.CommandKind;

/** Текст, який виконує PowerShell-хост. */
public record PowerShellCommand(String text) implements ParsedCommand {

    @Override
    public CommandKind kind() {
        return CommandKind.POWERSHELL;
    }
}
