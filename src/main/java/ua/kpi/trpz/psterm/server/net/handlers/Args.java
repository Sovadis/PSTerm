package ua.kpi.trpz.psterm.server.net.handlers;

import ua.kpi.trpz.psterm.protocol.ProtocolException;
import ua.kpi.trpz.psterm.server.session.SessionManager;
import ua.kpi.trpz.psterm.server.session.TerminalSession;

/** Перевірки аргументів запитів, спільні для обробників. */
final class Args {

    private Args() {
    }

    static String requireText(String value, String field) {
        if (value == null || value.isBlank()) {
            throw ProtocolException.invalidArgument("Поле " + field + " обов'язкове");
        }
        return value;
    }

    /** Знаходить живу сесію; інакше NOT_FOUND. */
    static TerminalSession session(SessionManager sessions, String sessionId) {
        return sessions.find(requireText(sessionId, "sessionId"))
                .orElseThrow(() -> new java.util.NoSuchElementException("Сесію не знайдено: " + sessionId));
    }
}
