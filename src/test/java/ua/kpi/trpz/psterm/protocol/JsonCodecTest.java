package ua.kpi.trpz.psterm.protocol;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.google.gson.JsonObject;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import ua.kpi.trpz.psterm.protocol.dto.CommandKind;
import ua.kpi.trpz.psterm.protocol.dto.OutputChunk;
import ua.kpi.trpz.psterm.protocol.dto.ProfileDto;
import ua.kpi.trpz.psterm.protocol.dto.Requests;
import ua.kpi.trpz.psterm.protocol.dto.Responses;
import ua.kpi.trpz.psterm.protocol.dto.StreamKind;

class JsonCodecTest {

    @Test
    void requestRoundTrip() {
        Message request = Message.request(7, MessageTypes.SESSION_EXECUTE, new Requests.Execute("s1", "dir"));

        Message decoded = JsonCodec.decode(JsonCodec.encode(request));

        assertEquals(7L, decoded.id());
        assertEquals(MessageKind.REQUEST, decoded.kind());
        assertEquals("session.execute", decoded.type());
        assertEquals(new Requests.Execute("s1", "dir"), decoded.payloadAs(Requests.Execute.class));
    }

    @Test
    void wireFormatUsesLowercaseKindAndOmitsNulls() {
        String json = JsonCodec.encode(Message.request(1, MessageTypes.SERVER_PING, null));

        assertTrue(json.contains("\"kind\":\"request\""), json);
        assertFalse(json.contains("error"), json);
        assertFalse(json.contains("\n"), json);
    }

    @Test
    void eventHasNoIdAndCarriesPayload() {
        Message event = Message.event(MessageTypes.EVENT_OUTPUT, new ua.kpi.trpz.psterm.protocol.dto.Events.Output(
                "s1", 5, StreamKind.STDERR, "помилка\n"));

        Message decoded = JsonCodec.decode(JsonCodec.encode(event));

        assertNull(decoded.id());
        assertEquals(MessageKind.EVENT, decoded.kind());
        var output = decoded.payloadAs(ua.kpi.trpz.psterm.protocol.dto.Events.Output.class);
        assertEquals(StreamKind.STDERR, output.stream());
        assertEquals("помилка\n", output.text());
    }

    @Test
    void failureCarriesErrorCode() {
        Message failure = Message.failure(3L, "x", ErrorCode.BUSY, "зайнято");

        Message decoded = JsonCodec.decode(JsonCodec.encode(failure));

        assertFalse(decoded.ok());
        assertEquals(ErrorCode.BUSY, decoded.error().code());
        assertEquals("зайнято", decoded.error().message());
    }

    @Test
    void responseKeepsRequestIdAndType() {
        Message request = Message.request(9, MessageTypes.SESSION_LIST, null);

        Message response = Message.response(request, new Responses.Execute(4, CommandKind.POWERSHELL));

        assertEquals(9L, response.id());
        assertEquals(MessageKind.RESPONSE, response.kind());
        assertEquals("session.list", response.type());
        assertTrue(response.ok());
        assertEquals(CommandKind.POWERSHELL, response.payloadAs(Responses.Execute.class).kind());
    }

    @Test
    void nestedListsAndEnumsSurviveRoundTrip() {
        Responses.Attach attach = new Responses.Attach("C:\\x", true,
                List.of(new OutputChunk(1, StreamKind.STDOUT, "a\nb"), new OutputChunk(2, StreamKind.INFO, "i")));

        Responses.Attach decoded = JsonCodec.decode(JsonCodec.encode(Message.response(
                Message.request(1, MessageTypes.SESSION_ATTACH, null), attach))).payloadAs(Responses.Attach.class);

        assertEquals(attach, decoded);
    }

    @Test
    void profileRoundTripKeepsAllFields() {
        ProfileDto profile = new ProfileDto(3L, "Dark", "dark", "Consolas", 16, 0x1E1E1E, 1200, 800, "C:\\ps.exe",
                "C:\\work", true, Map.of("COMMAND", 0xFF0000, "PATH", 0x00FF00));

        ProfileDto decoded = JsonCodec.fromJson(JsonCodec.toJson(profile), ProfileDto.class);

        assertEquals(profile, decoded);
    }

    @Test
    void missingPayloadGivesDefaultRecord() {
        Message message = new Message(1L, MessageKind.REQUEST, "x", true, null, null);

        Requests.Execute execute = message.payloadAs(Requests.Execute.class);

        assertNull(execute.sessionId());
        assertNull(execute.line());
    }

    @Test
    void textWithControlCharactersStaysOnOneLine() {
        Message event = Message.event("output", new ua.kpi.trpz.psterm.protocol.dto.Events.Output(
                "s", 1, StreamKind.STDOUT, "a\r\nb\u2028c\t\"q\""));

        String json = JsonCodec.encode(event);

        assertFalse(json.contains("\n") || json.contains("\r") || json.contains("\u2028"), json);
        assertEquals("a\r\nb\u2028c\t\"q\"",
                JsonCodec.decode(json).payloadAs(ua.kpi.trpz.psterm.protocol.dto.Events.Output.class).text());
    }

    @Test
    void malformedJsonIsInvalidArgument() {
        ProtocolException e = assertThrows(ProtocolException.class, () -> JsonCodec.decode("{not json"));

        assertEquals(ErrorCode.INVALID_ARGUMENT, e.code());
    }

    @Test
    void messageWithoutKindOrTypeIsRejected() {
        assertEquals(ErrorCode.INVALID_ARGUMENT,
                assertThrows(ProtocolException.class, () -> JsonCodec.decode("{\"id\":1}")).code());
        assertEquals(ErrorCode.INVALID_ARGUMENT,
                assertThrows(ProtocolException.class, () -> JsonCodec.decode("{\"kind\":\"request\"}")).code());
        assertEquals(ErrorCode.INVALID_ARGUMENT,
                assertThrows(ProtocolException.class, () -> JsonCodec.decode("")).code());
    }

    @Test
    void wrongPayloadTypeIsInvalidArgument() {
        JsonObject payload = new JsonObject();
        payload.addProperty("limit", "not-a-number");
        Message message = new Message(1L, MessageKind.REQUEST, "session.history", true, null, payload);

        assertEquals(ErrorCode.INVALID_ARGUMENT,
                assertThrows(ProtocolException.class, () -> message.payloadAs(Requests.History.class)).code());
    }
}
