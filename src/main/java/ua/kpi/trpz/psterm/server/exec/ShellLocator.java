package ua.kpi.trpz.psterm.server.exec;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.TimeUnit;
import ua.kpi.trpz.psterm.protocol.dto.ShellInfo;

/** Знаходить PowerShell: шлях із профілю, інакше pwsh.exe з PATH, інакше Windows PowerShell 5.1. */
public final class ShellLocator {

    private static final String VERSION_SCRIPT = "$PSVersionTable.PSVersion.ToString()";

    private final PathResolver pathResolver;
    private final Map<Path, String> versions = new ConcurrentHashMap<>();

    public ShellLocator(PathResolver pathResolver) {
        this.pathResolver = pathResolver;
    }

    /**
     * @param configuredPath шлях із профілю (може бути {@code null})
     * @throws IllegalStateException якщо PowerShell не знайдено
     */
    public ShellInfo locate(String configuredPath) {
        Path path = find(configuredPath)
                .orElseThrow(() -> new IllegalStateException("PowerShell не знайдено (ні pwsh.exe, ні powershell.exe)"));
        return new ShellInfo(path.toString(), versions.computeIfAbsent(path, ShellLocator::readVersion));
    }

    private Optional<Path> find(String configuredPath) {
        if (configuredPath != null && !configuredPath.isBlank()) {
            Path configured = Path.of(configuredPath);
            return Files.isRegularFile(configured) ? Optional.of(configured) : Optional.empty();
        }
        Optional<Path> pwsh = pathResolver.find("pwsh.exe");
        if (pwsh.isPresent()) {
            return pwsh;
        }
        String systemRoot = System.getenv("SystemRoot");
        if (systemRoot != null) {
            Path builtIn = Path.of(systemRoot, "System32", "WindowsPowerShell", "v1.0", "powershell.exe");
            if (Files.isRegularFile(builtIn)) {
                return Optional.of(builtIn);
            }
        }
        return pathResolver.find("powershell.exe");
    }

    private static String readVersion(Path shell) {
        try {
            Process process = new ProcessBuilder(shell.toString(), "-NoLogo", "-NoProfile", "-NonInteractive",
                    "-Command", VERSION_SCRIPT).redirectErrorStream(true).start();
            process.getOutputStream().close();
            String output = new String(process.getInputStream().readAllBytes(), StandardCharsets.UTF_8).trim();
            if (!process.waitFor(10, TimeUnit.SECONDS)) {
                process.destroyForcibly();
            }
            return output.isEmpty() ? "unknown" : output;
        } catch (IOException e) {
            return "unknown";
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            return "unknown";
        }
    }
}
