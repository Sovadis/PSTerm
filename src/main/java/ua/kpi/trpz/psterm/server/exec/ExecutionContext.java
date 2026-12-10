package ua.kpi.trpz.psterm.server.exec;

import java.nio.file.Path;

/** Умови виконання команди: поточний каталог сесії. */
public record ExecutionContext(Path cwd) {
}
