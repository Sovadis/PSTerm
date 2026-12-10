package ua.kpi.trpz.psterm.client.net;

import ua.kpi.trpz.psterm.protocol.dto.StreamKind;

/** Подія, яку клієнт отримує від сервера (або від самого з'єднання). */
public sealed interface ClientEvent {

    /** Новий фрагмент виводу сесії; {@code seq} зростає в межах сесії. */
    record OutputEvent(String sessionId, long seq, StreamKind stream, String text) implements ClientEvent {
    }

    /** Команду завершено; {@code cwd} — каталог сесії після команди. */
    record CommandFinishedEvent(String sessionId, long commandId, int exitCode, String cwd, long durationMs)
            implements ClientEvent {
    }

    /** Сесію закрито на сервері. */
    record SessionClosedEvent(String sessionId, String reason) implements ClientEvent {
    }

    /** PowerShell-хост сесії перезапущено (змінні скинуто, каталог збережено). */
    record HostRestartedEvent(String sessionId, String cwd, String reason) implements ClientEvent {
    }

    /** З'єднання із сервером втрачено (не викликається після {@link TerminalClient#close()}). */
    record ConnectionLostEvent(String reason) implements ClientEvent {
    }
}
