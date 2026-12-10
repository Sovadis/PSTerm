package ua.kpi.trpz.psterm.client.net;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import ua.kpi.trpz.psterm.protocol.dto.Responses;
import ua.kpi.trpz.psterm.server.app.DataDirectory;
import ua.kpi.trpz.psterm.server.app.ServerInfoFile;
import ua.kpi.trpz.psterm.server.app.ServerMain;

/**
 * Знаходить сервер або запускає вбудований: явний {@code --server host:port --token T}, інакше сервер із
 * {@code server.json} каталогу даних, інакше дочірній процес {@link ServerMain} із {@code --exit-when-idle}.
 */
public final class ServerLauncher {

    /** Підключений і автентифікований клієнт разом з відповіддю сервера на {@code hello}. */
    public record Connection(TerminalClient client, Responses.Hello hello) {
    }

    private static final String CLIENT_NAME = "PSTerminal";
    private static final long CONNECT_TIMEOUT_SECONDS = 10;
    private static final long EMBEDDED_START_TIMEOUT_MILLIS = 20_000;

    private ServerLauncher() {
    }

    /**
     * Підключається до сервера; блокує потік, тому викликати не в EDT.
     * Параметри: {@code --server host:port}, {@code --token T}, {@code --data-dir PATH}.
     *
     * @throws IOException якщо сервер недоступний і запустити вбудований не вдалося
     */
    public static Connection connect(String[] args) throws IOException {
        String server = null;
        String token = null;
        Path dataDirOverride = null;
        for (int i = 0; i < args.length; i++) {
            switch (args[i]) {
                case "--server" -> server = argument(args, ++i);
                case "--token" -> token = argument(args, ++i);
                case "--data-dir" -> dataDirOverride = Path.of(argument(args, ++i));
                default -> throw new IllegalArgumentException("Невідомий параметр: " + args[i]);
            }
        }
        if (server != null) {
            if (token == null) {
                throw new IllegalArgumentException("Для --server потрібен --token");
            }
            int colon = server.lastIndexOf(':');
            if (colon <= 0) {
                throw new IllegalArgumentException("Очікувався формат host:port, отримано " + server);
            }
            return open(server.substring(0, colon), Integer.parseInt(server.substring(colon + 1)), token);
        }
        Path dataDir = DataDirectory.resolve(dataDirOverride);
        Optional<Connection> running = connectToRunning(dataDir);
        return running.isPresent() ? running.get() : launchEmbedded(dataDir);
    }

    private static Optional<Connection> connectToRunning(Path dataDir) {
        Optional<ServerInfoFile.Info> info = ServerInfoFile.read(dataDir);
        if (info.isEmpty()) {
            return Optional.empty();
        }
        try {
            Connection connection = open(info.get().host(), info.get().port(), info.get().token());
            connection.client().ping().get(CONNECT_TIMEOUT_SECONDS, TimeUnit.SECONDS);
            return Optional.of(connection);
        } catch (IOException | ExecutionException | TimeoutException e) {
            return Optional.empty();
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            return Optional.empty();
        }
    }

    private static Connection launchEmbedded(Path dataDir) throws IOException {
        ServerInfoFile.delete(dataDir);
        Process process = new ProcessBuilder(embeddedCommand(dataDir))
                .redirectErrorStream(true)
                .redirectOutput(ProcessBuilder.Redirect.appendTo(dataDir.resolve("server.log").toFile()))
                .start();
        long deadline = System.currentTimeMillis() + EMBEDDED_START_TIMEOUT_MILLIS;
        try {
            while (System.currentTimeMillis() < deadline) {
                Optional<ServerInfoFile.Info> info = ServerInfoFile.read(dataDir);
                if (info.isPresent()) {
                    return open(info.get().host(), info.get().port(), info.get().token());
                }
                if (!process.isAlive()) {
                    throw new IOException("Вбудований сервер завершився з кодом " + process.exitValue()
                            + " (див. " + dataDir.resolve("server.log") + ")");
                }
                Thread.sleep(50);
            }
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new IOException("Очікування сервера перервано", e);
        }
        process.destroyForcibly();
        throw new IOException("Вбудований сервер не запустився за " + EMBEDDED_START_TIMEOUT_MILLIS / 1000 + " с");
    }

    private static List<String> embeddedCommand(Path dataDir) {
        Path bin = Path.of(System.getProperty("java.home"), "bin");
        Path windowless = bin.resolve("javaw.exe");
        List<String> command = new ArrayList<>();
        command.add((Files.isRegularFile(windowless) ? windowless : bin.resolve("java")).toString());
        command.add("-Dfile.encoding=UTF-8");
        command.add("-cp");
        command.add(System.getProperty("java.class.path"));
        command.add(ServerMain.class.getName());
        command.addAll(List.of("--port", "0", "--exit-when-idle", "--data-dir", dataDir.toString()));
        return command;
    }

    private static Connection open(String host, int port, String token) throws IOException {
        TerminalClient client = TerminalClient.connect(host, port);
        try {
            Responses.Hello hello = client.hello(token, CLIENT_NAME).get(CONNECT_TIMEOUT_SECONDS, TimeUnit.SECONDS);
            return new Connection(client, hello);
        } catch (ExecutionException | TimeoutException e) {
            client.close();
            throw new IOException("Сервер відхилив підключення: " + e.getCause(), e);
        } catch (InterruptedException e) {
            client.close();
            Thread.currentThread().interrupt();
            throw new IOException("Підключення перервано", e);
        }
    }

    private static String argument(String[] args, int index) {
        if (index >= args.length) {
            throw new IllegalArgumentException("Для параметра " + args[index - 1] + " потрібне значення");
        }
        return args[index];
    }
}
