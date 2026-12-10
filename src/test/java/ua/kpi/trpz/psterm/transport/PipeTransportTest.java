package ua.kpi.trpz.psterm.transport;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.util.concurrent.BlockingQueue;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.Test;

class PipeTransportTest {

    @Test
    void linesArriveAtThePeerInOrder() throws Exception {
        PipeTransport.Pair pair = PipeTransport.pair();
        BlockingQueue<String> received = new LinkedBlockingQueue<>();
        pair.second().setReceiver(received::add);
        pair.second().start();

        pair.first().send("one");
        pair.first().send("two");

        assertEquals("one", received.poll(5, TimeUnit.SECONDS));
        assertEquals("two", received.poll(5, TimeUnit.SECONDS));
    }

    @Test
    void linesSentBeforeStartAreDelivered() throws Exception {
        PipeTransport.Pair pair = PipeTransport.pair();
        BlockingQueue<String> received = new LinkedBlockingQueue<>();
        pair.first().send("early");
        pair.second().setReceiver(received::add);

        pair.second().start();

        assertEquals("early", received.poll(5, TimeUnit.SECONDS));
    }

    @Test
    void closeNotifiesBothEndsOnce() throws Exception {
        PipeTransport.Pair pair = PipeTransport.pair();
        AtomicInteger firstNotified = new AtomicInteger();
        AtomicInteger secondNotified = new AtomicInteger();
        CountDownLatch bothNotified = new CountDownLatch(2);
        pair.first().setCloseListener(() -> {
            firstNotified.incrementAndGet();
            bothNotified.countDown();
        });
        pair.second().setCloseListener(() -> {
            secondNotified.incrementAndGet();
            bothNotified.countDown();
        });
        pair.first().start();
        pair.second().start();

        pair.first().close();
        pair.first().close();
        pair.second().close();

        assertTrue(bothNotified.await(5, TimeUnit.SECONDS));
        Thread.sleep(100);
        assertEquals(1, firstNotified.get());
        assertEquals(1, secondNotified.get());
    }

    @Test
    void messagesSentBeforeCloseAreStillDelivered() throws Exception {
        PipeTransport.Pair pair = PipeTransport.pair();
        BlockingQueue<String> received = new LinkedBlockingQueue<>();
        CountDownLatch closed = new CountDownLatch(1);
        pair.second().setReceiver(received::add);
        pair.second().setCloseListener(closed::countDown);
        pair.second().start();

        pair.first().send("last");
        pair.first().close();

        assertTrue(closed.await(5, TimeUnit.SECONDS));
        assertEquals("last", received.poll());
    }

    @Test
    void sendAfterCloseFails() {
        PipeTransport.Pair pair = PipeTransport.pair();
        pair.first().close();

        assertThrows(IOException.class, () -> pair.first().send("x"));
    }
}
