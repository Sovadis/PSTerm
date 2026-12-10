package ua.kpi.trpz.psterm.server.exec;

/** Процес PowerShell-хоста завершився, поки виконувалася команда. */
final class HostTerminatedException extends Exception {

    HostTerminatedException(String message) {
        super(message);
    }
}
