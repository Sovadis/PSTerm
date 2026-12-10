package ua.kpi.trpz.psterm.transport;

import java.io.BufferedReader;
import java.io.BufferedWriter;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.OutputStreamWriter;
import java.net.Socket;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.function.Consumer;

/**
 * Транспорт поверх TCP: UTF-8, один рядок на повідомлення.
 * Рядок, довший за ліміт, обрізається до {@code maxLineLength + 1} символів, решта відкидається,
 * тож одержувач бачить перевищення ліміту, а пам'ять не зростає.
 */
public final class TcpTransport implements Transport {

    private static final System.Logger LOG = System.getLogger(TcpTransport.class.getName());

    private final Socket socket;
    private final int maxLineLength;
    private final BufferedReader reader;
    private final BufferedWriter writer;
    private final AtomicBoolean closed = new AtomicBoolean();
    private volatile Consumer<String> receiver = line -> { };
    private volatile Runnable closeListener = () -> { };

    public TcpTransport(Socket socket, int maxLineLength) throws IOException {
        this.socket = socket;
        this.maxLineLength = maxLineLength;
        socket.setTcpNoDelay(true);
        this.reader = new BufferedReader(new InputStreamReader(socket.getInputStream(), StandardCharsets.UTF_8));
        this.writer = new BufferedWriter(new OutputStreamWriter(socket.getOutputStream(), StandardCharsets.UTF_8));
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
        Thread.ofPlatform().daemon().name("tcp-reader-" + socket.getPort()).start(this::readLoop);
    }

    @Override
    public void send(String line) throws IOException {
        synchronized (writer) {
            writer.write(line);
            writer.write('\n');
            writer.flush();
        }
    }

    @Override
    public void close() {
        if (!closed.compareAndSet(false, true)) {
            return;
        }
        try {
            socket.close();
        } catch (IOException e) {
            LOG.log(System.Logger.Level.DEBUG, "Помилка закриття сокета", e);
        }
        closeListener.run();
    }

    private void readLoop() {
        try {
            String line;
            while ((line = readLine()) != null) {
                deliver(line);
            }
        } catch (IOException e) {
            LOG.log(System.Logger.Level.DEBUG, "З'єднання перервано", e);
        } finally {
            close();
        }
    }

    private void deliver(String line) {
        try {
            receiver.accept(line);
        } catch (RuntimeException e) {
            LOG.log(System.Logger.Level.ERROR, "Помилка обробки рядка", e);
        }
    }

    private String readLine() throws IOException {
        StringBuilder line = new StringBuilder();
        boolean any = false;
        int c;
        while ((c = reader.read()) != -1) {
            any = true;
            if (c == '\n') {
                return stripCarriageReturn(line);
            }
            if (line.length() <= maxLineLength) {
                line.append((char) c);
            }
        }
        return any ? stripCarriageReturn(line) : null;
    }

    private static String stripCarriageReturn(StringBuilder line) {
        int length = line.length();
        return length > 0 && line.charAt(length - 1) == '\r' ? line.substring(0, length - 1) : line.toString();
    }
}
