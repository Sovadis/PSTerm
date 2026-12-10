package ua.kpi.trpz.psterm.server.app;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.attribute.AclEntry;
import java.nio.file.attribute.AclFileAttributeView;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class ServerInfoFileTest {

    @TempDir
    Path dir;

    @Test
    void writtenInfoIsReadBack() throws IOException {
        ServerInfoFile.Info info = new ServerInfoFile.Info("127.0.0.1", 5555, "tok", 42);

        ServerInfoFile.write(dir, info);

        assertEquals(info, ServerInfoFile.read(dir).orElseThrow());
        assertTrue(Files.isRegularFile(dir.resolve("server.json")));
    }

    @Test
    void missingOrCorruptedFileGivesEmpty() throws IOException {
        assertTrue(ServerInfoFile.read(dir).isEmpty());

        Files.writeString(dir.resolve("server.json"), "{oops");
        assertTrue(ServerInfoFile.read(dir).isEmpty());

        Files.writeString(dir.resolve("server.json"), "{\"host\":\"h\"}");
        assertTrue(ServerInfoFile.read(dir).isEmpty());
    }

    @Test
    void deleteRemovesTheFileAndToleratesItsAbsence() throws IOException {
        ServerInfoFile.write(dir, new ServerInfoFile.Info("h", 1, "t", 1));

        ServerInfoFile.delete(dir);
        ServerInfoFile.delete(dir);

        assertFalse(Files.exists(dir.resolve("server.json")));
    }

    @Test
    void fileIsRestrictedToItsOwnerWhereSupported() throws IOException {
        Path file = dir.resolve("server.json");
        ServerInfoFile.write(dir, new ServerInfoFile.Info("h", 1, "secret", 1));

        AclFileAttributeView acl = Files.getFileAttributeView(file, AclFileAttributeView.class);
        if (acl != null) {
            for (AclEntry entry : acl.getAcl()) {
                assertEquals(acl.getOwner(), entry.principal());
            }
        } else {
            assertEquals("rw-------", java.nio.file.attribute.PosixFilePermissions.toString(
                    Files.getPosixFilePermissions(file)));
        }
    }

    @Test
    void rewritingReplacesThePreviousContent() throws IOException {
        ServerInfoFile.write(dir, new ServerInfoFile.Info("h", 1, "a", 1));
        ServerInfoFile.write(dir, new ServerInfoFile.Info("h", 2, "b", 2));

        assertEquals(2, ServerInfoFile.read(dir).orElseThrow().port());
    }
}
