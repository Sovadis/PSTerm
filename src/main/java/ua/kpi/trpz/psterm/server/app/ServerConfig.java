package ua.kpi.trpz.psterm.server.app;

import java.nio.file.Path;
import java.security.SecureRandom;
import java.util.HexFormat;

/**
 * Параметри запуску сервера.
 *
 * @param port 0 — вільний порт, який обирає система
 */
public record ServerConfig(String host, int port, Path dataDir, String token, boolean exitWhenIdle) {

    public static final String DEFAULT_HOST = "127.0.0.1";

    /** Розбирає аргументи {@code --port N --data-dir PATH --token T --exit-when-idle --host H}. */
    public static ServerConfig parse(String[] args) {
        String host = DEFAULT_HOST;
        int port = 0;
        Path dataDir = null;
        String token = null;
        boolean exitWhenIdle = false;
        for (int i = 0; i < args.length; i++) {
            switch (args[i]) {
                case "--host" -> host = value(args, ++i);
                case "--port" -> port = parsePort(value(args, ++i));
                case "--data-dir" -> dataDir = Path.of(value(args, ++i));
                case "--token" -> token = value(args, ++i);
                case "--exit-when-idle" -> exitWhenIdle = true;
                default -> throw new IllegalArgumentException("Невідомий параметр: " + args[i]);
            }
        }
        return new ServerConfig(host, port, DataDirectory.resolve(dataDir), token == null ? randomToken() : token,
                exitWhenIdle);
    }

    /** Випадковий 128-бітний токен у шістнадцятковому записі. */
    public static String randomToken() {
        byte[] bytes = new byte[16];
        new SecureRandom().nextBytes(bytes);
        return HexFormat.of().formatHex(bytes);
    }

    private static String value(String[] args, int index) {
        if (index >= args.length) {
            throw new IllegalArgumentException("Для параметра " + args[index - 1] + " потрібне значення");
        }
        return args[index];
    }

    private static int parsePort(String text) {
        try {
            int port = Integer.parseInt(text);
            if (port < 0 || port > 65535) {
                throw new NumberFormatException();
            }
            return port;
        } catch (NumberFormatException e) {
            throw new IllegalArgumentException("Некоректний порт: " + text);
        }
    }
}
