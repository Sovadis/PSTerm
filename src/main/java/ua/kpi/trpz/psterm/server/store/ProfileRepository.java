package ua.kpi.trpz.psterm.server.store;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.NoSuchElementException;
import java.util.Optional;
import java.util.Set;
import ua.kpi.trpz.psterm.protocol.dto.ProfileDto;

/** Профілі налаштувань і кольори підсвічування (з валідацією при збереженні). */
public final class ProfileRepository {

    private static final Set<String> TOKEN_KINDS = Set.of(
            "COMMAND", "PARAMETER", "VARIABLE", "STRING", "NUMBER", "COMMENT", "OPERATOR", "KEYWORD", "TYPE", "PATH");
    private static final String SELECT = "SELECT id, name, theme, font_family, font_size, background_rgb, "
            + "window_width, window_height, shell_path, start_dir, is_default FROM profile";

    private final Database database;

    public ProfileRepository(Database database) {
        this.database = database;
    }

    public List<ProfileDto> list() {
        return database.transaction(c -> {
            List<ProfileDto> profiles = new ArrayList<>();
            try (Statement statement = c.createStatement();
                 ResultSet rs = statement.executeQuery(SELECT + " ORDER BY id")) {
                while (rs.next()) {
                    profiles.add(read(c, rs));
                }
            }
            return profiles;
        });
    }

    public Optional<ProfileDto> get(long id) {
        return database.transaction(c -> find(c, id));
    }

    /** Профіль за замовчуванням; якщо жоден не позначено, береться перший. */
    public ProfileDto getDefault() {
        return database.transaction(c -> {
            try (Statement statement = c.createStatement();
                 ResultSet rs = statement.executeQuery(SELECT + " ORDER BY is_default DESC, id LIMIT 1")) {
                if (!rs.next()) {
                    throw new NoSuchElementException("Немає жодного профілю");
                }
                return read(c, rs);
            }
        });
    }

    /**
     * Створює профіль (id = null) або оновлює наявний.
     *
     * @throws IllegalArgumentException якщо значення поза допустимими межами або ім'я зайняте
     * @throws NoSuchElementException   якщо профілю з таким id немає
     */
    public ProfileDto save(ProfileDto profile) {
        validate(profile);
        return database.transaction(c -> {
            long id = profile.id() == null ? insert(c, profile) : update(c, profile);
            if (profile.isDefault()) {
                try (PreparedStatement ps = c.prepareStatement("UPDATE profile SET is_default = 0 WHERE id <> ?")) {
                    ps.setLong(1, id);
                    ps.executeUpdate();
                }
            }
            replaceColors(c, id, profile.syntaxColors());
            return find(c, id).orElseThrow();
        });
    }

    private static Optional<ProfileDto> find(Connection c, long id) throws SQLException {
        try (PreparedStatement ps = c.prepareStatement(SELECT + " WHERE id = ?")) {
            ps.setLong(1, id);
            try (ResultSet rs = ps.executeQuery()) {
                return rs.next() ? Optional.of(read(c, rs)) : Optional.empty();
            }
        }
    }

    private static void validate(ProfileDto p) {
        requireText(p.name(), "name");
        requireText(p.theme(), "theme");
        requireText(p.fontFamily(), "fontFamily");
        requireRange(p.fontSize(), 8, 48, "fontSize");
        requireRange(p.windowWidth(), 400, 7680, "windowWidth");
        requireRange(p.windowHeight(), 300, 4320, "windowHeight");
        requireRange(p.backgroundRgb(), 0, 0xFFFFFF, "backgroundRgb");
        if (p.syntaxColors() == null) {
            throw new IllegalArgumentException("syntaxColors не задано");
        }
        p.syntaxColors().forEach((kind, rgb) -> {
            if (!TOKEN_KINDS.contains(kind)) {
                throw new IllegalArgumentException("Невідомий вид токена: " + kind);
            }
            requireRange(rgb == null ? -1 : rgb, 0, 0xFFFFFF, "syntaxColors." + kind);
        });
    }

    private static void requireText(String value, String field) {
        if (value == null || value.isBlank()) {
            throw new IllegalArgumentException("Поле " + field + " не може бути порожнім");
        }
    }

    private static void requireRange(int value, int min, int max, String field) {
        if (value < min || value > max) {
            throw new IllegalArgumentException("Поле " + field + " поза межами " + min + ".." + max);
        }
    }

    private static long insert(Connection c, ProfileDto p) throws SQLException {
        String sql = "INSERT INTO profile (name, theme, font_family, font_size, background_rgb, window_width, "
                + "window_height, shell_path, start_dir, is_default) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?)";
        try (PreparedStatement ps = c.prepareStatement(sql, Statement.RETURN_GENERATED_KEYS)) {
            bind(ps, p);
            ps.executeUpdate();
            try (ResultSet keys = ps.getGeneratedKeys()) {
                keys.next();
                return keys.getLong(1);
            }
        } catch (SQLException e) {
            throw translate(e, p);
        }
    }

    private static long update(Connection c, ProfileDto p) throws SQLException {
        String sql = "UPDATE profile SET name = ?, theme = ?, font_family = ?, font_size = ?, background_rgb = ?, "
                + "window_width = ?, window_height = ?, shell_path = ?, start_dir = ?, is_default = ? WHERE id = ?";
        try (PreparedStatement ps = c.prepareStatement(sql)) {
            bind(ps, p);
            ps.setLong(11, p.id());
            if (ps.executeUpdate() == 0) {
                throw new NoSuchElementException("Профіль " + p.id() + " не знайдено");
            }
            return p.id();
        } catch (SQLException e) {
            throw translate(e, p);
        }
    }

    private static void bind(PreparedStatement ps, ProfileDto p) throws SQLException {
        ps.setString(1, p.name());
        ps.setString(2, p.theme());
        ps.setString(3, p.fontFamily());
        ps.setInt(4, p.fontSize());
        ps.setInt(5, p.backgroundRgb());
        ps.setInt(6, p.windowWidth());
        ps.setInt(7, p.windowHeight());
        ps.setString(8, blankToNull(p.shellPath()));
        ps.setString(9, blankToNull(p.startDir()));
        ps.setInt(10, p.isDefault() ? 1 : 0);
    }

    private static RuntimeException translate(SQLException e, ProfileDto p) throws SQLException {
        if (e.getMessage() != null && e.getMessage().contains("UNIQUE")) {
            return new IllegalArgumentException("Профіль з іменем «" + p.name() + "» вже існує");
        }
        throw e;
    }

    private static void replaceColors(Connection c, long profileId, Map<String, Integer> colors) throws SQLException {
        try (PreparedStatement clear = c.prepareStatement("DELETE FROM syntax_color WHERE profile_id = ?")) {
            clear.setLong(1, profileId);
            clear.executeUpdate();
        }
        try (PreparedStatement insert = c.prepareStatement(
                "INSERT INTO syntax_color (profile_id, token_kind, rgb) VALUES (?, ?, ?)")) {
            for (Map.Entry<String, Integer> entry : colors.entrySet()) {
                insert.setLong(1, profileId);
                insert.setString(2, entry.getKey());
                insert.setInt(3, entry.getValue());
                insert.addBatch();
            }
            insert.executeBatch();
        }
    }

    private static ProfileDto read(Connection c, ResultSet rs) throws SQLException {
        long id = rs.getLong("id");
        Map<String, Integer> colors = new LinkedHashMap<>();
        try (PreparedStatement ps = c.prepareStatement(
                "SELECT token_kind, rgb FROM syntax_color WHERE profile_id = ? ORDER BY token_kind")) {
            ps.setLong(1, id);
            try (ResultSet colorRows = ps.executeQuery()) {
                while (colorRows.next()) {
                    colors.put(colorRows.getString(1), colorRows.getInt(2));
                }
            }
        }
        return new ProfileDto(id, rs.getString("name"), rs.getString("theme"), rs.getString("font_family"),
                rs.getInt("font_size"), rs.getInt("background_rgb"), rs.getInt("window_width"),
                rs.getInt("window_height"), rs.getString("shell_path"), rs.getString("start_dir"),
                rs.getInt("is_default") == 1, colors);
    }

    private static String blankToNull(String value) {
        return value == null || value.isBlank() ? null : value;
    }
}
