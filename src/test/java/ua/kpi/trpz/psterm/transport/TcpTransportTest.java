package ua.kpi.trpz.psterm.transport;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.OutputStream;
import java.net.ServerSocket;
import java.net.Socket;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.BlockingQueue;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class TcpTransportTest {

    private ServerSocket listener;
    private Socket raw;
    private TcpTransport transport;
    private final BlockingQueue<String> received = new LinkedBlockingQueue<>();
    private final CountDownLatch closed = new CountDownLatch(1);

    @BeforeEach
    void connect() throws Exception {
        listener = new ServerSocket(0, 1, java.net.InetAddress.getLoopbackAddress());
        raw = new Socket(java.net.InetAddress.getLoopbackAddress(), listener.getLocalPort());
        transport = new TcpTransport(listener.accept(), 100);
        transport.setReceiver(received::add);
        transport.setCloseListener(closed::countDown);
        transport.start();
    }

    @AfterEach
    void disconnect() throws Exception {
        transport.close();
        raw.close();
        listener.close();
    }

    private void write(String text) throws Exception {
        OutputStream out = raw.getOutputStream();
        out.write(text.getBytes(StandardCharsets.UTF_8));
        out.flush();
    }

    @Test
    void readsUtf8LinesAndStripsCarriageReturn() throws Exception {
        write("привіт\r\nдругий\n");

        assertEquals("привіт", received.poll(5, TimeUnit.SECONDS));
        assertEquals("другий", received.poll(5, TimeUnit.SECONDS));
    }

    @Test
    void sendAppendsNewlineAndEncodesUtf8() throws Exception {
        transport.send("відповідь");

        byte[] buffer = new byte[64];
        int count = raw.getInputStream().read(buffer);

        assertEquals("відповідь\n", new String(buffer, 0, count, StandardCharsets.UTF_8));
    }

    @Test
    void oversizedLineIsTruncatedJustAboveTheLimitAndNextLineIsIntact() throws Exception {
        write("x".repeat(5000) + "\nok\n");

        String first = received.poll(5, TimeUnit.SECONDS);
        assertEquals(101, first.length());
        assertEquals("ok", received.poll(5, TimeUnit.SECONDS));
    }

    @Test
    void lineAtTheLimitIsDeliveredWhole() throws Exception {
        write("y".repeat(100) + "\n");

        assertEquals(100, received.poll(5, TimeUnit.SECONDS).length());
    }

    @Test
    void remoteDisconnectFiresCloseListener() throws Exception {
        raw.close();

        assertTrue(closed.await(5, TimeUnit.SECONDS));
    }

    @Test
    void lastLineWithoutNewlineIsDeliveredAtEndOfStream() throws Exception {
        write("tail");
        raw.shutdownOutput();

        assertEquals("tail", received.poll(5, TimeUnit.SECONDS));
        assertTrue(closed.await(5, TimeUnit.SECONDS));
    }
}
