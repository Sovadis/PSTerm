package ua.kpi.trpz.psterm.server.app;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;

/** Каталог даних застосунку (база, server.json): за замовчуванням {@code %LOCALAPPDATA%\PSTerminal}. */
public final class DataDirectory {

    private DataDirectory() {
    }

    /** Повертає (і створює) заданий каталог або каталог за замовчуванням. */
    public static Path resolve(Path override) {
        Path directory = override != null ? override : defaultPath();
        try {
            return Files.createDirectories(directory.toAbsolutePath());
        } catch (IOException e) {
            throw new UncheckedIOException("Не вдалося створити каталог даних " + directory, e);
        }
    }

    public static Path defaultPath() {
        String localAppData = System.getenv("LOCALAPPDATA");
        return localAppData != null && !localAppData.isBlank()
                ? Path.of(localAppData, "PSTerminal")
                : Path.of(System.getProperty("user.home"), ".psterminal");
    }
}
