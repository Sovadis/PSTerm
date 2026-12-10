package ua.kpi.trpz.psterm.server.app;

import java.io.IOException;
import ua.kpi.trpz.psterm.server.net.TerminalServer;

/** Точка входу автономного сервера терміналу. */
public final class ServerMain {

    private ServerMain() {
    }

    /** Параметри: {@code --port N --data-dir PATH --token T --exit-when-idle --host H}. */
    public static void main(String[] args) throws IOException, InterruptedException {
        ServerConfig config;
        try {
            config = ServerConfig.parse(args);
        } catch (IllegalArgumentException e) {
            System.err.println(e.getMessage());
            System.err.println("Використання: ServerMain [--host H] [--port N] [--data-dir PATH] [--token T] [--exit-when-idle]");
            System.exit(2);
            return;
        }
        TerminalServer server = new TerminalServer(config);
        Runtime.getRuntime().addShutdownHook(new Thread(server::stop));
        server.start();
        System.out.println("PSTerminal server listening on " + config.host() + ":" + server.port());
        server.awaitTermination();
    }
}
