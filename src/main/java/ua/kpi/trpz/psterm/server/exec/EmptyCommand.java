package ua.kpi.trpz.psterm.server.exec;

import ua.kpi.trpz.psterm.protocol.dto.CommandKind;

/** Порожній рядок або пробіли. */
public record EmptyCommand() implements ParsedCommand {

    @Override
    public CommandKind kind() {
        return CommandKind.EMPTY;
    }
}
