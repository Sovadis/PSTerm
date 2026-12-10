package ua.kpi.trpz.psterm.protocol;

import com.google.gson.JsonObject;

/**
 * Обгортка повідомлення протоколу (один JSON-об'єкт на рядок).
 * Поля зі значенням {@code null} у JSON не передаються.
 */
public record Message(Long id, MessageKind kind, String type, boolean ok, ErrorInfo error, JsonObject payload) {

    public static Message request(long id, String type, Object payload) {
        return new Message(id, MessageKind.REQUEST, type, true, null, JsonCodec.toPayload(payload));
    }

    public static Message response(Message request, Object payload) {
        return new Message(request.id(), MessageKind.RESPONSE, request.type(), true, null, JsonCodec.toPayload(payload));
    }

    public static Message failure(Long id, String type, ErrorCode code, String message) {
        return new Message(id, MessageKind.RESPONSE, type, false, new ErrorInfo(code, message), null);
    }

    public static Message event(String type, Object payload) {
        return new Message(null, MessageKind.EVENT, type, true, null, JsonCodec.toPayload(payload));
    }

    /** Розбирає корисне навантаження у запис; відсутнє навантаження дає запис зі значеннями за замовчуванням. */
    public <T> T payloadAs(Class<T> type) {
        return JsonCodec.fromPayload(payload, type);
    }
}
