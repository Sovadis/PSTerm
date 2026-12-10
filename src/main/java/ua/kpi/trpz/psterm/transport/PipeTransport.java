package ua.kpi.trpz.psterm.transport;

import java.io.IOException;
import java.util.concurrent.BlockingQueue;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.function.Consumer;

/** Пара з'єднаних у пам'яті транспортів для тестів і вбудованого режиму. */
public final class PipeTransport implements Transport {

    /** Два кінці каналу: що надіслано в один, приходить у другий. */
    public record Pair(PipeTransport first, PipeTransport second) {
    }

    private static final String CLOSED = new String("<closed>");

    private final BlockingQueue<String> inbox = new LinkedBlockingQueue<>();
    private final AtomicBoolean closed = new AtomicBoolean();
    private volatile PipeTransport peer;
    private volatile Consumer<String> receiver = line -> { };
    private volatile Runnable closeListener = () -> { };

    private PipeTransport() {
    }

    public static Pair pair() {
        PipeTransport first = new PipeTransport();
        PipeTransport second = new PipeTransport();
        first.peer = second;
        second.peer = first;
        return new Pair(first, second);
    }

    @Override
    public void setReceiver(Consumer<String> receiver) {
        this.receiver = receiver;
    }

    @Override
    public void setCloseListener(Runnable listener) {
        this.closeListener = listener;
    }

    @Override
    public void start() {
        Thread.ofPlatform().daemon().name("pipe-reader").start(this::readLoop);
    }

    @Override
    public void send(String line) throws IOException {
        if (closed.get()) {
            throw new IOException("Канал закрито");
        }
        peer.inbox.add(line);
    }

    @Override
    public void close() {
        if (closed.compareAndSet(false, true)) {
            inbox.add(CLOSED);
            peer.inbox.add(CLOSED);
        }
    }

    private void readLoop() {
        try {
            while (true) {
                String line = inbox.take();
                if (line == CLOSED) {
                    break;
                }
                receiver.accept(line);
            }
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
        closed.set(true);
        closeListener.run();
    }
}
