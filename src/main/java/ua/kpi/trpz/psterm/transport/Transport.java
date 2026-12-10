package ua.kpi.trpz.psterm.transport;

import java.io.IOException;
import java.util.function.Consumer;

/** Канал передачі рядків протоколу; реалізація моста для {@code TerminalClient} та сервера. */
public interface Transport {

    /** Надсилає один рядок (без символу кінця рядка). */
    void send(String line) throws IOException;

    /** Задає одержувача рядків; викликається до {@link #start()}. */
    void setReceiver(Consumer<String> receiver);

    /** Задає дію, що виконується один раз після закриття каналу; викликається до {@link #start()}. */
    void setCloseListener(Runnable listener);

    /** Починає читання вхідних рядків. */
    void start();

    /** Закриває канал; слухач закриття викликається один раз. */
    void close();
}
