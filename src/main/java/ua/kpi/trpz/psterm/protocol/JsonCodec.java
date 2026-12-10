package ua.kpi.trpz.psterm.protocol;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonObject;
import com.google.gson.JsonParseException;

/** Кодування повідомлень протоколу в JSON-рядки і назад. */
public final class JsonCodec {

    /** Максимальна довжина рядка запиту (символів), що приймає сервер. */
    public static final int MAX_REQUEST_LENGTH = 1 << 20;

    private static final Gson GSON = new GsonBuilder().disableHtmlEscaping().create();

    private JsonCodec() {
    }

    public static String encode(Message message) {
        return GSON.toJson(message);
    }

    /** Розбирає рядок у повідомлення; некоректний JSON дає {@link ProtocolException} з кодом INVALID_ARGUMENT. */
    public static Message decode(String line) {
        Message message;
        try {
            message = GSON.fromJson(line, Message.class);
        } catch (JsonParseException e) {
            throw ProtocolException.invalidArgument("Некоректний JSON: " + e.getMessage());
        }
        if (message == null || message.kind() == null || message.type() == null) {
            throw ProtocolException.invalidArgument("Повідомлення має містити kind і type");
        }
        return message;
    }

    public static JsonObject toPayload(Object payload) {
        return payload == null ? new JsonObject() : GSON.toJsonTree(payload).getAsJsonObject();
    }

    public static <T> T fromPayload(JsonObject payload, Class<T> type) {
        try {
            return GSON.fromJson(payload == null ? new JsonObject() : payload, type);
        } catch (JsonParseException e) {
            throw ProtocolException.invalidArgument("Некоректне навантаження: " + e.getMessage());
        }
    }

    public static String toJson(Object value) {
        return GSON.toJson(value);
    }

    public static <T> T fromJson(String json, Class<T> type) {
        return GSON.fromJson(json, type);
    }
}
