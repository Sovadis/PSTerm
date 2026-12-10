package ua.kpi.trpz.psterm.server.exec;

import java.nio.file.Path;

/** Сповіщення про те, що PowerShell-хост перезапущено. */
@FunctionalInterface
public interface HostRestartListener {

    /** @param reason {@code cancelled} (команду скасовано) або {@code host-exited} (процес завершився) */
    void hostRestarted(Path cwd, String reason);
}
