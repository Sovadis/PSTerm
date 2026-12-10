package ua.kpi.trpz.psterm.protocol;

/** Опис помилки у відповіді сервера. */
public record ErrorInfo(ErrorCode code, String message) {
}
