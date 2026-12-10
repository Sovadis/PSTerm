package ua.kpi.trpz.psterm.server.exec;

import java.io.File;
import java.nio.file.Files;
import java.nio.file.InvalidPathException;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

/** Пошук файлу за іменем у каталогах зі змінної PATH. */
public final class PathResolver {

    private final List<Path> directories;

    public PathResolver(List<Path> directories) {
        this.directories = List.copyOf(directories);
    }

    /** Каталоги зі змінної середовища PATH процесу. */
    public static PathResolver system() {
        List<Path> directories = new ArrayList<>();
        String path = System.getenv("PATH");
        if (path != null) {
            for (String entry : path.split(File.pathSeparator)) {
                try {
                    if (!entry.isBlank()) {
                        directories.add(Path.of(entry.replace("\"", "")));
                    }
                } catch (InvalidPathException ignored) {
                    // некоректний елемент PATH пропускаємо
                }
            }
        }
        return new PathResolver(directories);
    }

    public Optional<Path> find(String fileName) {
        for (Path directory : directories) {
            Path candidate = directory.resolve(fileName);
            if (Files.isRegularFile(candidate)) {
                return Optional.of(candidate);
            }
        }
        return Optional.empty();
    }
}
