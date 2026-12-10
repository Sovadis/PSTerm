package ua.kpi.trpz.psterm.protocol;

/** Коди помилок, які сервер повертає у відповіді з {@code ok=false}. */
public enum ErrorCode {
    UNAUTHENTICATED,
    INVALID_ARGUMENT,
    NOT_FOUND,
    /** Команда в цій сесії вже виконується. */
    BUSY,
    INTERNAL,
    TOO_LARGE
}
