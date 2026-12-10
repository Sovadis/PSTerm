package ua.kpi.trpz.psterm.server.net;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.google.gson.JsonParseException;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.NoSuchElementException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import ua.kpi.trpz.psterm.protocol.ErrorCode;
import ua.kpi.trpz.psterm.protocol.JsonCodec;
import ua.kpi.trpz.psterm.protocol.Message;
import ua.kpi.trpz.psterm.protocol.MessageKind;
import ua.kpi.trpz.psterm.protocol.MessageTypes;
import ua.kpi.trpz.psterm.protocol.ProtocolException;
import ua.kpi.trpz.psterm.protocol.dto.OutputChunk;
import ua.kpi.trpz.psterm.protocol.dto.Requests;
import ua.kpi.trpz.psterm.protocol.dto.Responses;
import ua.kpi.trpz.psterm.server.net.handlers.HelloHandler;
import ua.kpi.trpz.psterm.server.session.BusyException;
import ua.kpi.trpz.psterm.server.session.TerminalSession;
import ua.kpi.trpz.psterm.testsupport.SessionFixture;

class RequestRouterTest {

    private static final class FakeContext implements ConnectionContext {
        boolean authenticated;
        boolean closed;
        final List<Runnable> afterReply = new ArrayList<>();

        @Override
        public boolean authenticated() {
            return authenticated;
        }

        @Override
        public void authenticate() {
            authenticated = true;
        }

        @Override
        public List<OutputChunk> attach(TerminalSession session) {
            return List.of();
        }

        @Override
        public void afterReply(Runnable action) {
            afterReply.add(action);
        }

        @Override
        public void close() {
            closed = true;
        }

        void runAfterReply() {
            afterReply.forEach(Runnable::run);
        }
    }

    @TempDir
    Path dir;

    private SessionFixture fixture;
    private RequestRouter router;
    private FakeContext context;

    @BeforeEach
    void setUp() {
        fixture = new SessionFixture(dir);
        context = new FakeContext();
        router = new RequestRouter(Map.of(
                MessageTypes.HELLO, new HelloHandler(new AuthGuard("secret"), fixture.sessions, "1.0", dir),
                "echo", (ctx, request) -> request.payloadAs(Requests.Execute.class),
                "busy", (ctx, request) -> {
                    throw new BusyException("зайнято");
                },
                "missing", (ctx, request) -> {
                    throw new NoSuchElementException("немає");
                },
                "illegal", (ctx, request) -> {
                    throw new IllegalArgumentException("погано");
                },
                "badjson", (ctx, request) -> {
                    throw new JsonParseException("зламано");
                },
                "protocol", (ctx, request) -> {
                    throw new ProtocolException(ErrorCode.TOO_LARGE, "завелике");
                },
                "boom", (ctx, request) -> {
                    throw new IllegalStateException("збій");
                },
                "plain", (ctx, request) -> null));
    }

    @org.junit.jupiter.api.AfterEach
    void tearDown() {
        fixture.close();
    }

    private Message route(String type) {
        return route(Message.request(1, type, new Requests.Execute("s", "line")));
    }

    private Message route(Message request) {
        return router.route(context, JsonCodec.encode(request));
    }

    private Message authenticated(String type) {
        context.authenticate();
        return route(type);
    }

    private static void assertError(ErrorCode code, Message response) {
        assertFalse(response.ok(), "очікувалась помилка");
        assertEquals(MessageKind.RESPONSE, response.kind());
        assertEquals(code, response.error().code());
    }

    @Test
    void requestBeforeHelloIsUnauthenticatedAndClosesTheConnection() {
        Message response = route("echo");

        assertError(ErrorCode.UNAUTHENTICATED, response);
        assertEquals(1L, response.id());
        context.runAfterReply();
        assertTrue(context.closed);
    }

    @Test
    void helloWithWrongTokenIsUnauthenticatedAndClosesTheConnection() {
        Message response = route(Message.request(2, MessageTypes.HELLO, new Requests.Hello("wrong", "t", 1)));

        assertError(ErrorCode.UNAUTHENTICATED, response);
        assertFalse(context.authenticated);
        context.runAfterReply();
        assertTrue(context.closed);
    }

    @Test
    void helloWithoutTokenIsUnauthenticated() {
        Message response = route(Message.request(2, MessageTypes.HELLO, new Requests.Hello(null, "t", 1)));

        assertError(ErrorCode.UNAUTHENTICATED, response);
    }

    @Test
    void helloWithCorrectTokenOpensTheConnection() {
        Message response = route(Message.request(2, MessageTypes.HELLO, new Requests.Hello("secret", "t", 1)));

        assertTrue(response.ok());
        assertTrue(context.authenticated);
        assertEquals("1.0", response.payloadAs(Responses.Hello.class).serverVersion());
        assertEquals(dir.toString(), response.payloadAs(Responses.Hello.class).dataDir());
        assertTrue(context.afterReply.isEmpty());
    }

    @Test
    void helloWithUnsupportedProtocolVersionIsInvalidArgument() {
        Message response = route(Message.request(2, MessageTypes.HELLO, new Requests.Hello("secret", "t", 99)));

        assertError(ErrorCode.INVALID_ARGUMENT, response);
        assertFalse(context.authenticated);
    }

    @Test
    void unknownTypeIsInvalidArgumentAndKeepsTheConnection() {
        Message response = authenticated("no.such.type");

        assertError(ErrorCode.INVALID_ARGUMENT, response);
        assertEquals("no.such.type", response.type());
        assertTrue(context.afterReply.isEmpty());
    }

    @Test
    void malformedJsonIsInvalidArgument() {
        context.authenticate();

        Message response = router.route(context, "{broken");

        assertError(ErrorCode.INVALID_ARGUMENT, response);
        assertNull(response.id());
    }

    @Test
    void messageWithoutTypeIsInvalidArgument() {
        context.authenticate();

        assertError(ErrorCode.INVALID_ARGUMENT, router.route(context, "{\"id\":1,\"kind\":\"request\"}"));
    }

    @Test
    void eventSentToServerIsInvalidArgument() {
        context.authenticate();

        assertError(ErrorCode.INVALID_ARGUMENT, router.route(context,
                JsonCodec.encode(Message.event("output", Map.of()))));
    }

    @Test
    void requestWithoutIdIsInvalidArgument() {
        context.authenticate();

        assertError(ErrorCode.INVALID_ARGUMENT, router.route(context, "{\"kind\":\"request\",\"type\":\"echo\"}"));
    }

    @Test
    void oversizedLineIsTooLargeWithoutParsing() {
        context.authenticate();

        Message response = router.route(context, "x".repeat(JsonCodec.MAX_REQUEST_LENGTH + 1));

        assertError(ErrorCode.TOO_LARGE, response);
    }

    @Test
    void lineAtTheLimitIsStillParsed() {
        context.authenticate();
        int overhead = JsonCodec.encode(Message.request(1, "echo", new Requests.Execute("s", ""))).length();
        String padding = "x".repeat(JsonCodec.MAX_REQUEST_LENGTH - overhead);
        String line = JsonCodec.encode(Message.request(1, "echo", new Requests.Execute("s", padding)));

        Message response = router.route(context, line);

        assertEquals(JsonCodec.MAX_REQUEST_LENGTH, line.length());
        assertTrue(response.ok());
    }

    @Test
    void successfulHandlerResultBecomesResponsePayload() {
        Message response = authenticated("echo");

        assertTrue(response.ok());
        assertEquals(1L, response.id());
        assertEquals("echo", response.type());
        assertEquals(new Requests.Execute("s", "line"), response.payloadAs(Requests.Execute.class));
    }

    @Test
    void handlerReturningNothingGivesEmptyOkResponse() {
        assertTrue(authenticated("plain").ok());
    }

    @Test
    void handlerExceptionsAreMappedToErrorCodes() {
        context.authenticate();

        assertError(ErrorCode.BUSY, route("busy"));
        assertError(ErrorCode.NOT_FOUND, route("missing"));
        assertError(ErrorCode.INVALID_ARGUMENT, route("illegal"));
        assertError(ErrorCode.INVALID_ARGUMENT, route("badjson"));
        assertError(ErrorCode.TOO_LARGE, route("protocol"));
        assertError(ErrorCode.INTERNAL, route("boom"));
        assertTrue(context.afterReply.isEmpty());
    }

    @Test
    void errorMessageIsPassedToTheClient() {
        context.authenticate();

        assertEquals("зайнято", route("busy").error().message());
        assertEquals("збій", route("boom").error().message());
    }
}
