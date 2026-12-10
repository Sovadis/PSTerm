package ua.kpi.trpz.psterm.server.exec;

import java.nio.file.Files;
import java.nio.file.InvalidPathException;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.Set;

/**
 * Визначає, чи рядок є запуском виконуваного файлу, чи його має виконати PowerShell.
 * Виконуваним вважається рядок, у якому перший токен має розширення .exe/.com/.bat/.cmd і вказує на наявний файл,
 * а поза одинарними лапками немає метасимволів PowerShell.
 */
public final class CommandClassifier {

    private static final Set<String> EXTENSIONS = Set.of(".exe", ".com", ".bat", ".cmd");
    private static final String META_OUTSIDE_QUOTES = "|;&<>`$";
    private static final String META_IN_DOUBLE_QUOTES = "`$";

    private final PathResolver pathResolver;

    public CommandClassifier(PathResolver pathResolver) {
        this.pathResolver = pathResolver;
    }

    public ParsedCommand classify(String line, Path cwd) {
        if (line == null || line.isBlank()) {
            return new EmptyCommand();
        }
        List<String> tokens = tokenize(line);
        if (tokens == null || tokens.isEmpty()) {
            return new PowerShellCommand(line);
        }
        return resolve(tokens.get(0), cwd)
                .<ParsedCommand>map(executable -> new ExecutableCommand(executable, tokens.subList(1, tokens.size())))
                .orElseGet(() -> new PowerShellCommand(line));
    }

    private Optional<Path> resolve(String token, Path cwd) {
        String lower = token.toLowerCase(Locale.ROOT);
        if (EXTENSIONS.stream().noneMatch(lower::endsWith)) {
            return Optional.empty();
        }
        try {
            if (token.indexOf('\\') >= 0 || token.indexOf('/') >= 0 || token.indexOf(':') >= 0) {
                Path path = cwd.resolve(token).normalize();
                return Files.isRegularFile(path) ? Optional.of(path) : Optional.empty();
            }
            return pathResolver.find(token);
        } catch (InvalidPathException e) {
            return Optional.empty();
        }
    }

    /** Розбиває рядок на токени з урахуванням лапок; {@code null}, якщо є метасимволи або лапки не закрито. */
    private static List<String> tokenize(String line) {
        List<String> tokens = new ArrayList<>();
        StringBuilder current = new StringBuilder();
        boolean inToken = false;
        char quote = 0;
        for (int i = 0; i < line.length(); i++) {
            char c = line.charAt(i);
            if (quote != 0) {
                if (c == quote) {
                    quote = 0;
                } else if (quote == '"' && META_IN_DOUBLE_QUOTES.indexOf(c) >= 0) {
                    return null;
                } else {
                    current.append(c);
                }
            } else if (c == '\'' || c == '"') {
                quote = c;
                inToken = true;
            } else if (Character.isWhitespace(c)) {
                if (inToken) {
                    tokens.add(current.toString());
                    current.setLength(0);
                    inToken = false;
                }
            } else if (META_OUTSIDE_QUOTES.indexOf(c) >= 0) {
                return null;
            } else {
                current.append(c);
                inToken = true;
            }
        }
        if (quote != 0) {
            return null;
        }
        if (inToken) {
            tokens.add(current.toString());
        }
        return tokens;
    }
}
