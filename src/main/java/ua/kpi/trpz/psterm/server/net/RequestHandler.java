package ua.kpi.trpz.psterm.server.net;

import ua.kpi.trpz.psterm.protocol.Message;

/** Обробник одного типу запитів. */
@FunctionalInterface
public interface RequestHandler {

    /**
     * @return корисне навантаження відповіді (запис) або {@code null}
     * @throws Exception будь-яка помилка перетворюється {@link RequestRouter} на відповідь із кодом помилки
     */
    Object handle(ConnectionContext context, Message request) throws Exception;
}
