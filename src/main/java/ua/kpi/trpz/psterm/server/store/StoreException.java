package ua.kpi.trpz.psterm.server.store;

/** Помилка доступу до бази даних. */
public final class StoreException extends RuntimeException {

    public StoreException(String message, Throwable cause) {
        super(message, cause);
    }
}
