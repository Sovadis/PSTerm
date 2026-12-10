package ua.kpi.trpz.psterm.server.store;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.file.Path;
import java.util.Map;
import java.util.NoSuchElementException;
import java.util.function.UnaryOperator;
import java.util.stream.Stream;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;
import ua.kpi.trpz.psterm.protocol.dto.ProfileDto;

class ProfileRepositoryTest {

    @TempDir
    Path dir;

    private Database database;
    private ProfileRepository repository;

    @BeforeEach
    void open() {
        database = new Database(dir.resolve("p.db"));
        repository = new ProfileRepository(database);
    }

    @AfterEach
    void close() {
        database.close();
    }

    private static ProfileDto draft(String name) {
        return new ProfileDto(null, name, "dark", "Consolas", 16, 0x101010, 1280, 720, "C:\\ps\\pwsh.exe", "C:\\work",
                false, Map.of("COMMAND", 0x112233, "STRING", 0x445566));
    }

    @Test
    void createAssignsIdAndStoresEverything() {
        ProfileDto saved = repository.save(draft("Work"));

        assertNotNull(saved.id());
        assertEquals("Work", saved.name());
        assertEquals("dark", saved.theme());
        assertEquals(16, saved.fontSize());
        assertEquals(0x101010, saved.backgroundRgb());
        assertEquals("C:\\ps\\pwsh.exe", saved.shellPath());
        assertEquals("C:\\work", saved.startDir());
        assertEquals(Map.of("COMMAND", 0x112233, "STRING", 0x445566), saved.syntaxColors());
        assertEquals(saved, repository.get(saved.id()).orElseThrow());
    }

    @Test
    void updateReplacesFieldsAndColors() {
        ProfileDto saved = repository.save(draft("Work"));

        ProfileDto changed = repository.save(new ProfileDto(saved.id(), "Work2", "light", "Courier New", 20, 0xFFFFFF,
                900, 600, null, null, false, Map.of("PATH", 0x00FF00)));

        assertEquals(saved.id(), changed.id());
        assertEquals("Work2", changed.name());
        assertEquals(20, changed.fontSize());
        assertNull(changed.shellPath());
        assertEquals(Map.of("PATH", 0x00FF00), changed.syntaxColors());
        assertEquals(2, repository.list().size());
    }

    @Test
    void blankPathsAreStoredAsNull() {
        ProfileDto saved = repository.save(new ProfileDto(null, "Blank", "light", "Consolas", 14, 0xFFFFFF, 800, 600,
                "  ", "", false, Map.of()));

        assertNull(saved.shellPath());
        assertNull(saved.startDir());
    }

    @Test
    void defaultFlagMovesToTheNewProfile() {
        ProfileDto original = repository.getDefault();
        ProfileDto promoted = repository.save(new ProfileDto(null, "Main", "dark", "Consolas", 14, 0, 1000, 700, null,
                null, true, Map.of()));

        assertEquals(promoted.id(), repository.getDefault().id());
        assertFalse(repository.get(original.id()).orElseThrow().isDefault());
    }

    @Test
    void unknownIdIsNotFound() {
        assertTrue(repository.get(999).isEmpty());
        ProfileDto ghost = new ProfileDto(999L, "Ghost", "light", "Consolas", 14, 0, 800, 600, null, null, false,
                Map.of());

        assertThrows(NoSuchElementException.class, () -> repository.save(ghost));
    }

    @Test
    void duplicateNameIsRejected() {
        repository.save(draft("Same"));

        assertThrows(IllegalArgumentException.class, () -> repository.save(draft("Same")));
        assertEquals(2, repository.list().size());
    }

    private static ProfileDto numbers(ProfileDto p, int fontSize, int width, int height, int background) {
        return new ProfileDto(null, "Invalid", p.theme(), p.fontFamily(), fontSize, background, width, height, null,
                null, false, p.syntaxColors());
    }

    private static ProfileDto colors(ProfileDto p, Map<String, Integer> colors) {
        return new ProfileDto(null, "Invalid", p.theme(), p.fontFamily(), 14, 0, 1000, 700, null, null, false, colors);
    }

    private static ProfileDto texts(String name, String theme, String font) {
        return new ProfileDto(null, name, theme, font, 14, 0, 1000, 700, null, null, false, Map.of());
    }

    static Stream<Arguments> invalidProfiles() {
        return Stream.of(
                Arguments.of("fontSize 7", (UnaryOperator<ProfileDto>) p -> numbers(p, 7, 1000, 700, 0)),
                Arguments.of("fontSize 49", (UnaryOperator<ProfileDto>) p -> numbers(p, 49, 1000, 700, 0)),
                Arguments.of("width 399", (UnaryOperator<ProfileDto>) p -> numbers(p, 14, 399, 700, 0)),
                Arguments.of("width 7681", (UnaryOperator<ProfileDto>) p -> numbers(p, 14, 7681, 700, 0)),
                Arguments.of("height 299", (UnaryOperator<ProfileDto>) p -> numbers(p, 14, 1000, 299, 0)),
                Arguments.of("height 4321", (UnaryOperator<ProfileDto>) p -> numbers(p, 14, 1000, 4321, 0)),
                Arguments.of("background negative", (UnaryOperator<ProfileDto>) p -> numbers(p, 14, 1000, 700, -1)),
                Arguments.of("background too large", (UnaryOperator<ProfileDto>) p -> numbers(p, 14, 1000, 700, 0x1000000)),
                Arguments.of("blank name", (UnaryOperator<ProfileDto>) p -> texts(" ", "t", "f")),
                Arguments.of("blank theme", (UnaryOperator<ProfileDto>) p -> texts("N", "", "f")),
                Arguments.of("missing font", (UnaryOperator<ProfileDto>) p -> texts("N", "t", null)),
                Arguments.of("unknown token kind", (UnaryOperator<ProfileDto>) p -> colors(p, Map.of("BOGUS", 1))),
                Arguments.of("colour out of range", (UnaryOperator<ProfileDto>) p -> colors(p, Map.of("COMMAND", 0x1000000))),
                Arguments.of("negative colour", (UnaryOperator<ProfileDto>) p -> colors(p, Map.of("COMMAND", -5))),
                Arguments.of("missing colours", (UnaryOperator<ProfileDto>) p -> colors(p, null)));
    }

    @ParameterizedTest(name = "{0}")
    @MethodSource("invalidProfiles")
    void invalidProfileIsRejectedAndNothingIsStored(String ignored, UnaryOperator<ProfileDto> breakIt) {
        ProfileDto invalid = breakIt.apply(draft("Invalid"));

        assertThrows(IllegalArgumentException.class, () -> repository.save(invalid));
        assertEquals(1, repository.list().size());
    }

    @Test
    void boundaryValuesAreAccepted() {
        ProfileDto min = repository.save(new ProfileDto(null, "Min", "t", "f", 8, 0, 400, 300, null, null, false, Map.of()));
        ProfileDto max = repository.save(new ProfileDto(null, "Max", "t", "f", 48, 0xFFFFFF, 7680, 4320, null, null, false,
                Map.of("COMMAND", 0xFFFFFF)));

        assertEquals(8, min.fontSize());
        assertEquals(7680, max.windowWidth());
    }

    @Test
    void removingTheProfileRowCascadesToItsColours() {
        ProfileDto saved = repository.save(draft("Cascade"));

        int remaining = database.transaction(c -> {
            try (var statement = c.createStatement()) {
                statement.executeUpdate("DELETE FROM profile WHERE id = " + saved.id());
                try (var rs = statement.executeQuery("SELECT COUNT(*) FROM syntax_color WHERE profile_id = " + saved.id())) {
                    return rs.getInt(1);
                }
            }
        });

        assertEquals(0, remaining);
    }
}
