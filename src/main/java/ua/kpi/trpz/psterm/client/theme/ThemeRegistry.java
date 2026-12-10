package ua.kpi.trpz.psterm.client.theme;

import java.util.List;

/** Реєстр тем: нова тема — один клас-фабрика і один рядок у `FACTORIES`. */
public final class ThemeRegistry {

    private static final List<ThemeFactory> FACTORIES = List.of(
            new LightThemeFactory(),
            new DarkThemeFactory(),
            new SolarizedLightThemeFactory(),
            new HighContrastThemeFactory());

    private ThemeRegistry() {
    }

    /** Ідентифікатори тем у порядку реєстрації. */
    public static List<String> ids() {
        return FACTORIES.stream().map(ThemeFactory::id).toList();
    }

    /** Фабрика теми за ідентифікатором. */
    public static ThemeFactory get(String id) {
        return FACTORIES.stream()
                .filter(factory -> factory.id().equals(id))
                .findFirst()
                .orElseThrow(() -> new IllegalArgumentException("Невідома тема: " + id));
    }

    /** Тема за замовчуванням (світла). */
    public static ThemeFactory defaultTheme() {
        return FACTORIES.get(0);
    }
}
