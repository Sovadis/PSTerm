package ua.kpi.trpz.psterm.server.net;

import com.google.gson.JsonParseException;
import java.util.Map;
import java.util.NoSuchElementException;
import ua.kpi.trpz.psterm.protocol.ErrorCode;
import ua.kpi.trpz.psterm.protocol.JsonCodec;
import ua.kpi.trpz.psterm.protocol.Message;
import ua.kpi.trpz.psterm.protocol.MessageKind;
import ua.kpi.trpz.psterm.protocol.MessageTypes;
import ua.kpi.trpz.psterm.protocol.ProtocolException;
import ua.kpi.trpz.psterm.server.session.BusyException;

/**
 * Розбирає рядок запиту, перевіряє автентифікацію і викликає обробник за типом запиту.
 * Будь-яка помилка перетворюється на відповідь {@code ok=false}; з'єднання при цьому не розривається,
 * крім випадку невдалої автентифікації.
 */
public final class RequestRouter {

    private static final System.Logger LOG = System.getLogger(RequestRouter.class.getName());

    private final Map<String, RequestHandler> handlers;

    public RequestRouter(Map<String, RequestHandler> handlers) {
        this.handlers = Map.copyOf(handlers);
    }

    /** Обробляє один вхідний рядок і повертає відповідь. */
    public Message route(ConnectionContext context, String line) {
        if (line.length() > JsonCodec.MAX_REQUEST_LENGTH) {
            return Message.failure(null, MessageTypes.ERROR, ErrorCode.TOO_LARGE,
                    "Запит перевищує " + JsonCodec.MAX_REQUEST_LENGTH + " символів");
        }
        Message request;
        try {
            request = JsonCodec.decode(line);
        } catch (ProtocolException e) {
            return Message.failure(null, MessageTypes.ERROR, e.code(), e.getMessage());
        }
        if (request.kind() != MessageKind.REQUEST || request.id() == null) {
            return Message.failure(request.id(), request.type(), ErrorCode.INVALID_ARGUMENT,
                    "Очікувався запит з id");
        }
        if (!context.authenticated() && !MessageTypes.HELLO.equals(request.type())) {
            return rejectUnauthenticated(context, request, "Спершу потрібен hello з коректним токеном");
        }
        RequestHandler handler = handlers.get(request.type());
        if (handler == null) {
            return Message.failure(request.id(), request.type(), ErrorCode.INVALID_ARGUMENT,
                    "Невідомий тип запиту: " + request.type());
        }
        try {
            return Message.response(request, handler.handle(context, request));
        } catch (ProtocolException e) {
            if (e.code() == ErrorCode.UNAUTHENTICATED) {
                return rejectUnauthenticated(context, request, e.getMessage());
            }
            return Message.failure(request.id(), request.type(), e.code(), e.getMessage());
        } catch (BusyException e) {
            return Message.failure(request.id(), request.type(), ErrorCode.BUSY, e.getMessage());
        } catch (NoSuchElementException e) {
            return Message.failure(request.id(), request.type(), ErrorCode.NOT_FOUND, e.getMessage());
        } catch (IllegalArgumentException | JsonParseException e) {
            return Message.failure(request.id(), request.type(), ErrorCode.INVALID_ARGUMENT, e.getMessage());
        } catch (Exception e) {
            LOG.log(System.Logger.Level.ERROR, "Помилка обробки запиту " + request.type(), e);
            return Message.failure(request.id(), request.type(), ErrorCode.INTERNAL,
                    e.getMessage() == null ? e.toString() : e.getMessage());
        }
    }

    private static Message rejectUnauthenticated(ConnectionContext context, Message request, String reason) {
        context.afterReply(context::close);
        return Message.failure(request.id(), request.type(), ErrorCode.UNAUTHENTICATED, reason);
    }
}
