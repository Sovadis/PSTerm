package ua.kpi.trpz.psterm.server.app;

import com.google.gson.JsonParseException;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.attribute.AclEntry;
import java.nio.file.attribute.AclEntryPermission;
import java.nio.file.attribute.AclEntryType;
import java.nio.file.attribute.AclFileAttributeView;
import java.nio.file.attribute.PosixFilePermissions;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import ua.kpi.trpz.psterm.protocol.JsonCodec;

/** Файл {@code server.json} у каталозі даних: адреса, токен і pid запущеного сервера. */
public final class ServerInfoFile {

    public static final String FILE_NAME = "server.json";

    /** Відомості про запущений сервер. */
    public record Info(String host, int port, String token, long pid) {
    }

    private ServerInfoFile() {
    }

    /** Записує файл; доступ обмежується власником, де файлова система це підтримує. */
    public static void write(Path dataDir, Info info) throws IOException {
        Path file = dataDir.resolve(FILE_NAME);
        Files.writeString(file, JsonCodec.toJson(info), StandardCharsets.UTF_8);
        restrictToOwner(file);
    }

    /** Читає файл; {@code empty}, якщо його немає або він пошкоджений. */
    public static Optional<Info> read(Path dataDir) {
        Path file = dataDir.resolve(FILE_NAME);
        try {
            Info info = JsonCodec.fromJson(Files.readString(file, StandardCharsets.UTF_8), Info.class);
            return info == null || info.token() == null || info.port() <= 0 ? Optional.empty() : Optional.of(info);
        } catch (IOException | JsonParseException e) {
            return Optional.empty();
        }
    }

    public static void delete(Path dataDir) {
        try {
            Files.deleteIfExists(dataDir.resolve(FILE_NAME));
        } catch (IOException ignored) {
            // файл може бути зайнятий; наступний запуск його перезапише
        }
    }

    private static void restrictToOwner(Path file) throws IOException {
        if (Files.getFileStore(file).supportsFileAttributeView("posix")) {
            Files.setPosixFilePermissions(file, PosixFilePermissions.fromString("rw-------"));
            return;
        }
        AclFileAttributeView acl = Files.getFileAttributeView(file, AclFileAttributeView.class);
        if (acl != null) {
            AclEntry ownerOnly = AclEntry.newBuilder()
                    .setType(AclEntryType.ALLOW)
                    .setPrincipal(acl.getOwner())
                    .setPermissions(Set.of(AclEntryPermission.values()))
                    .build();
            acl.setAcl(List.of(ownerOnly));
        }
    }
}
