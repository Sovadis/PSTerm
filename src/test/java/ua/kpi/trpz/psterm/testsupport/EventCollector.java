package ua.kpi.trpz.psterm.testsupport;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.BlockingQueue;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.TimeUnit;
import java.util.function.Consumer;
import java.util.function.Predicate;
import ua.kpi.trpz.psterm.client.net.ClientEvent;
import ua.kpi.trpz.psterm.protocol.dto.StreamKind;

/** Збирає події клієнта в чергу з очікуванням потрібної події. */
public final class EventCollector implements Consumer<ClientEvent> {

    private final BlockingQueue<ClientEvent> events = new LinkedBlockingQueue<>();
    private final List<ClientEvent> seen = new ArrayList<>();

    @Override
    public void accept(ClientEvent event) {
        events.add(event);
    }

    /** Чекає на першу подію потрібного типу, що задовольняє умову; решту подій запам'ятовує. */
    public <T extends ClientEvent> T await(Class<T> type, Predicate<T> condition, long seconds) throws InterruptedException {
        long deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(seconds);
        while (true) {
            long left = deadline - System.nanoTime();
            ClientEvent event = left <= 0 ? null : events.poll(left, TimeUnit.NANOSECONDS);
            if (event == null) {
                throw new AssertionError("Не дочекались події " + type.getSimpleName() + "; бачили: " + seen);
            }
            synchronized (seen) {
                seen.add(event);
            }
            if (type.isInstance(event) && condition.test(type.cast(event))) {
                return type.cast(event);
            }
        }
    }

    public <T extends ClientEvent> T await(Class<T> type, long seconds) throws InterruptedException {
        return await(type, event -> true, seconds);
    }

    /** Чекає завершення команди та повертає весь stdout, що надійшов до цього моменту. */
    public String awaitFinishedStdout(String sessionId, long seconds) throws InterruptedException {
        await(ClientEvent.CommandFinishedEvent.class, event -> event.sessionId().equals(sessionId), seconds);
        return stdout(sessionId);
    }

    public String stdout(String sessionId) {
        StringBuilder text = new StringBuilder();
        synchronized (seen) {
            for (ClientEvent event : seen) {
                if (event instanceof ClientEvent.OutputEvent output && output.sessionId().equals(sessionId)
                        && output.stream() == StreamKind.STDOUT) {
                    text.append(output.text());
                }
            }
        }
        return text.toString();
    }

    public void forget() {
        synchronized (seen) {
            seen.clear();
        }
        events.clear();
    }
}
