package ua.kpi.trpz.psterm.server.session;

/** У сесії вже виконується команда. */
public final class BusyException extends IllegalStateException {

    public BusyException(String message) {
        super(message);
    }
}
