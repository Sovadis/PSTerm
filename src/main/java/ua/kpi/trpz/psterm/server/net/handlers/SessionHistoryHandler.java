package ua.kpi.trpz.psterm.server.net.handlers;

import java.util.NoSuchElementException;
import ua.kpi.trpz.psterm.protocol.Message;
import ua.kpi.trpz.psterm.protocol.ProtocolException;
import ua.kpi.trpz.psterm.protocol.dto.Requests;
import ua.kpi.trpz.psterm.protocol.dto.Responses;
import ua.kpi.trpz.psterm.server.net.ConnectionContext;
import ua.kpi.trpz.psterm.server.net.RequestHandler;
import ua.kpi.trpz.psterm.server.store.HistoryRepository;
import ua.kpi.trpz.psterm.server.store.SessionRecordRepository;

/** {@code session.history}: останні команди сесії (також закритої). */
public final class SessionHistoryHandler implements RequestHandler {

    private final SessionRecordRepository records;
    private final HistoryRepository history;

    public SessionHistoryHandler(SessionRecordRepository records, HistoryRepository history) {
        this.records = records;
        this.history = history;
    }

    @Override
    public Object handle(ConnectionContext context, Message request) {
        Requests.History query = request.payloadAs(Requests.History.class);
        String sessionId = Args.requireText(query.sessionId(), "sessionId");
        if (query.limit() <= 0) {
            throw ProtocolException.invalidArgument("Поле limit має бути додатним");
        }
        if (!records.exists(sessionId)) {
            throw new NoSuchElementException("Сесію не знайдено: " + sessionId);
        }
        return new Responses.History(history.recent(sessionId, query.limit()));
    }
}
