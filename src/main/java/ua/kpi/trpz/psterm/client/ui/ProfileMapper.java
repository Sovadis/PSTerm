package ua.kpi.trpz.psterm.client.ui;

import java.util.EnumMap;
import java.util.LinkedHashMap;
import java.util.Map;
import ua.kpi.trpz.psterm.client.highlight.TokenKind;
import ua.kpi.trpz.psterm.client.model.ProfileSettings;
import ua.kpi.trpz.psterm.client.theme.ThemeFactory;
import ua.kpi.trpz.psterm.client.theme.ThemeRegistry;
import ua.kpi.trpz.psterm.protocol.dto.ProfileDto;

/** Перетворення профілю між DTO протоколу та змінюваними налаштуваннями клієнта. */
final class ProfileMapper {

    private ProfileMapper() {
    }

    /** Налаштування з профілю сервера; невідома тема замінюється темою за замовчуванням. */
    static ProfileSettings toSettings(ProfileDto dto) {
        ProfileSettings settings = new ProfileSettings();
        if (dto.id() != null) {
            settings.setId(dto.id());
        }
        settings.setName(dto.name());
        ThemeFactory theme = knownTheme(dto.theme());
        settings.setThemeId(theme.id());
        settings.setFontFamily(dto.fontFamily());
        settings.setFontSize(dto.fontSize());
        settings.setBackgroundRgb(dto.backgroundRgb());
        settings.setWindowSize(dto.windowWidth(), dto.windowHeight());
        settings.setShellPath(dto.shellPath());
        settings.setStartDir(dto.startDir());
        settings.putSyntaxColors(theme.createPalette().rgb());
        Map<TokenKind, Integer> stored = new EnumMap<>(TokenKind.class);
        dto.syntaxColors().forEach((name, rgb) -> {
            try {
                stored.put(TokenKind.valueOf(name), rgb);
            } catch (IllegalArgumentException ignored) {
                // вид лексем, невідомий цій версії клієнта
            }
        });
        settings.putSyntaxColors(stored);
        return settings;
    }

    /** Профіль для збереження на сервері (колір {@code PLAIN} береться з теми й не зберігається). */
    static ProfileDto toDto(ProfileSettings settings) {
        Map<String, Integer> colors = new LinkedHashMap<>();
        for (TokenKind kind : TokenKind.values()) {
            if (kind != TokenKind.PLAIN) {
                colors.put(kind.name(), settings.getSyntaxColor(kind));
            }
        }
        return new ProfileDto(settings.getId() == 0 ? null : settings.getId(), settings.getName(),
                settings.getThemeId(), settings.getFontFamily(), settings.getFontSize(),
                settings.getBackgroundRgb(), settings.getWindowWidth(), settings.getWindowHeight(),
                settings.getShellPath(), settings.getStartDir(), true, colors);
    }

    private static ThemeFactory knownTheme(String id) {
        try {
            return ThemeRegistry.get(id);
        } catch (IllegalArgumentException e) {
            return ThemeRegistry.defaultTheme();
        }
    }
}
