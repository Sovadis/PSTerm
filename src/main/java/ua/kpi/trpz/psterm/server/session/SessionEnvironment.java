package ua.kpi.trpz.psterm.server.session;

import java.nio.charset.Charset;
import java.util.concurrent.Executor;
import ua.kpi.trpz.psterm.server.exec.CommandClassifier;
import ua.kpi.trpz.psterm.server.store.HistoryRepository;
import ua.kpi.trpz.psterm.server.store.SessionRecordRepository;

/** Спільні для всіх сесій служби: класифікатор, сховища, пул потоків виконання команд. */
public record SessionEnvironment(CommandClassifier classifier, Charset consoleCharset, HistoryRepository history,
                                 SessionRecordRepository records, Executor executor) {
}
