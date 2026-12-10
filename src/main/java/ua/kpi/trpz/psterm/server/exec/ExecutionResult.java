package ua.kpi.trpz.psterm.server.exec;

import java.nio.file.Path;

/** Результат виконання команди: код завершення та каталог сесії після команди. */
public record ExecutionResult(int exitCode, Path cwd) {
}
