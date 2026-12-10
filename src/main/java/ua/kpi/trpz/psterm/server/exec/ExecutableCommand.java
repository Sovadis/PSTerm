package ua.kpi.trpz.psterm.server.exec;

import java.nio.file.Path;
import java.util.List;
import ua.kpi.trpz.psterm.protocol.dto.CommandKind;

/** Запуск виконуваного файлу (.exe/.bat/.cmd/.com) без участі PowerShell. */
public record ExecutableCommand(Path executable, List<String> args) implements ParsedCommand {

    @Override
    public CommandKind kind() {
        return CommandKind.EXECUTABLE;
    }
}
