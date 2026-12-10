package ua.kpi.trpz.psterm.tools;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;
import ua.kpi.trpz.psterm.client.net.ClientEvent;
import ua.kpi.trpz.psterm.client.net.TerminalClient;
import ua.kpi.trpz.psterm.server.app.ServerConfig;
import ua.kpi.trpz.psterm.server.net.TerminalServer;

/**
 * Вимірює затримку «команда → перший вивід» для {@code Write-Output 1} в уже запущеній сесії через TCP
 * (NFR1: медіана ≤ 150 мс) і час старту нової сесії (≤ 3 с). Сервер піднімається в цьому ж процесі
 * на тимчасовому каталозі даних.
 */
public final class LatencyBenchmark {

    private static final int WARM_UP = 10;
    private static final int RUNS = 100;
    private static final String COMMAND = "Write-Output 1";

    private LatencyBenchmark() {
    }

    public static void main(String[] args) throws Exception {
        Path dataDir = Files.createTempDirectory("psterm-bench");
        ServerConfig config = new ServerConfig(ServerConfig.DEFAULT_HOST, 0, dataDir, ServerConfig.randomToken(), false);
        try (TerminalServer server = new TerminalServer(config)) {
            server.start();
            try (TerminalClient client = TerminalClient.connect(config.host(), server.port())) {
                client.hello(config.token(), "LatencyBenchmark").get(30, TimeUnit.SECONDS);
                run(client);
            }
        }
    }

    private static void run(TerminalClient client) throws Exception {
        long startNanos = System.nanoTime();
        String sessionId = client.createSession(null, null).get(30, TimeUnit.SECONDS).sessionId();
        double startupMs = (System.nanoTime() - startNanos) / 1e6;

        Probe probe = new Probe(sessionId);
        client.addEventListener(probe);
        double[] samples = new double[RUNS];
        for (int i = 0; i < WARM_UP + RUNS; i++) {
            double elapsed = probe.measure(client);
            if (i >= WARM_UP) {
                samples[i - WARM_UP] = elapsed;
            }
        }
        Arrays.sort(samples);
        System.out.printf("session start: %.1f ms%n", startupMs);
        System.out.printf("command '%s' -> first output over TCP:%n", COMMAND);
        System.out.printf("n=%d median=%.2f ms p95=%.2f ms max=%.2f ms%n", RUNS, percentile(samples, 50),
                percentile(samples, 95), Arrays.stream(samples).max().orElse(0));
    }

    private static double percentile(double[] sorted, int percent) {
        int index = (int) Math.ceil(percent / 100.0 * sorted.length) - 1;
        return sorted[Math.max(0, Math.min(index, sorted.length - 1))];
    }

    /** Слухач подій одного вимірювання: фіксує момент першого виводу і завершення команди. */
    private static final class Probe implements java.util.function.Consumer<ClientEvent> {
        private final String sessionId;
        private volatile CompletableFuture<Long> firstOutput = new CompletableFuture<>();
        private volatile CompletableFuture<Void> finished = new CompletableFuture<>();

        Probe(String sessionId) {
            this.sessionId = sessionId;
        }

        double measure(TerminalClient client) throws Exception {
            firstOutput = new CompletableFuture<>();
            finished = new CompletableFuture<>();
            long start = System.nanoTime();
            client.execute(sessionId, COMMAND);
            long arrival = firstOutput.get(30, TimeUnit.SECONDS);
            finished.get(30, TimeUnit.SECONDS);
            return (arrival - start) / 1e6;
        }

        @Override
        public void accept(ClientEvent event) {
            long now = System.nanoTime();
            if (event instanceof ClientEvent.OutputEvent output && output.sessionId().equals(sessionId)) {
                firstOutput.complete(now);
            } else if (event instanceof ClientEvent.CommandFinishedEvent done && done.sessionId().equals(sessionId)) {
                finished.complete(null);
            }
        }
    }
}
