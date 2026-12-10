package ua.kpi.trpz.psterm.testsupport;

import java.io.IOException;
import java.net.Socket;
import java.util.concurrent.BlockingQueue;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.TimeUnit;
import ua.kpi.trpz.psterm.protocol.JsonCodec;
import ua.kpi.trpz.psterm.protocol.Message;
import ua.kpi.trpz.psterm.transport.TcpTransport;

/** Низькорівневий клієнт для перевірки протоколу без {@code TerminalClient}. */
public final class RawClient implements AutoCloseable {

    private final TcpTransport transport;
    private final BlockingQueue<String> lines = new LinkedBlockingQueue<>();
    private final CountDownLatch closed = new CountDownLatch(1);

    public RawClient(int port) throws IOException {
        transport = new TcpTransport(new Socket("127.0.0.1", port), 64 << 20);
        transport.setReceiver(lines::add);
        transport.setCloseListener(closed::countDown);
        transport.start();
    }

    public void sendLine(String line) throws IOException {
        transport.send(line);
    }

    public void send(Message message) throws IOException {
        transport.send(JsonCodec.encode(message));
    }

    public Message receive() throws InterruptedException {
        String line = lines.poll(10, TimeUnit.SECONDS);
        if (line == null) {
            throw new AssertionError("Відповідь не надійшла");
        }
        return JsonCodec.decode(line);
    }

    public boolean awaitClosed(long seconds) throws InterruptedException {
        return closed.await(seconds, TimeUnit.SECONDS);
    }

    @Override
    public void close() {
        transport.close();
    }
}
