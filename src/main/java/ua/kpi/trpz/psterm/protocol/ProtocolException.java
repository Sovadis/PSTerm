package ua.kpi.trpz.psterm.protocol;

/** Помилка протоколу з кодом; сервер повертає її у відповіді, клієнт отримує нею збій майбутнього результату. */
public final class ProtocolException extends RuntimeException {

    private final ErrorCode code;

    public ProtocolException(ErrorCode code, String message) {
        super(message);
        this.code = code;
    }

    public ErrorCode code() {
        return code;
    }

    public static ProtocolException invalidArgument(String message) {
        return new ProtocolException(ErrorCode.INVALID_ARGUMENT, message);
    }
}
