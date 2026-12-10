package ua.kpi.trpz.psterm.server.exec;

/** Завершує процес разом з усіма нащадками. */
public final class ProcessTreeKiller {

    private ProcessTreeKiller() {
    }

    public static void kill(ProcessHandle process) {
        process.descendants().toList().forEach(ProcessHandle::destroyForcibly);
        process.destroyForcibly();
    }
}
