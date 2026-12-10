package ua.kpi.trpz.psterm.client.model;

import java.util.Collections;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.function.Consumer;
import ua.kpi.trpz.psterm.client.highlight.TokenKind;
import ua.kpi.trpz.psterm.client.theme.ThemeFactory;
import ua.kpi.trpz.psterm.client.theme.ThemeRegistry;

/**
 * Змінюваний профіль налаштувань терміналу; кожна зміна сповіщає слухачів (Observer).
 * Колір кожного виду лексем завжди заданий. Використовується з потоку UI.
 */
public final class ProfileSettings {

    public static final int MIN_FONT_SIZE = 8;
    public static final int MAX_FONT_SIZE = 48;
    public static final int MIN_WINDOW_WIDTH = 400;
    public static final int MAX_WINDOW_WIDTH = 7680;
    public static final int MIN_WINDOW_HEIGHT = 300;
    public static final int MAX_WINDOW_HEIGHT = 4320;
    private static final int MAX_RGB = 0xFFFFFF;

    private final List<Consumer<ProfileSettings>> listeners = new CopyOnWriteArrayList<>();
    private final Map<TokenKind, Integer> syntaxColors = new EnumMap<>(TokenKind.class);
    private long id;
    private String name;
    private String themeId;
    private String fontFamily;
    private int fontSize;
    private int backgroundRgb;
    private int windowWidth;
    private int windowHeight;
    private String shellPath;
    private String startDir;

    /** Профіль за замовчуванням: світла тема, Consolas 14, вікно 1100×700. */
    public ProfileSettings() {
        ThemeFactory theme = ThemeRegistry.defaultTheme();
        name = "Default";
        themeId = theme.id();
        fontFamily = "Consolas";
        fontSize = 14;
        backgroundRgb = theme.createSurface().background();
        windowWidth = 1100;
        windowHeight = 700;
        syntaxColors.putAll(theme.createPalette().rgb());
    }

    /** Незалежна копія без слухачів. */
    public ProfileSettings copy() {
        ProfileSettings copy = new ProfileSettings();
        copy.copyValuesFrom(this);
        return copy;
    }

    /** Замінює всі значення значеннями іншого профілю одним сповіщенням; слухачі лишаються. */
    public void assignFrom(ProfileSettings other) {
        copyValuesFrom(other);
        fireChanged();
    }

    /** Реєструє слухача, якого викликають після кожної зміни. */
    public void addChangeListener(Consumer<ProfileSettings> listener) {
        listeners.add(listener);
    }

    /** Знімає слухача. */
    public void removeChangeListener(Consumer<ProfileSettings> listener) {
        listeners.remove(listener);
    }

    public long getId() {
        return id;
    }

    public void setId(long id) {
        if (this.id != id) {
            this.id = id;
            fireChanged();
        }
    }

    public String getName() {
        return name;
    }

    public void setName(String name) {
        Objects.requireNonNull(name);
        if (!name.equals(this.name)) {
            this.name = name;
            fireChanged();
        }
    }

    public String getThemeId() {
        return themeId;
    }

    public void setThemeId(String themeId) {
        Objects.requireNonNull(themeId);
        if (!themeId.equals(this.themeId)) {
            this.themeId = themeId;
            fireChanged();
        }
    }

    public String getFontFamily() {
        return fontFamily;
    }

    public void setFontFamily(String fontFamily) {
        Objects.requireNonNull(fontFamily);
        if (!fontFamily.equals(this.fontFamily)) {
            this.fontFamily = fontFamily;
            fireChanged();
        }
    }

    public int getFontSize() {
        return fontSize;
    }

    public void setFontSize(int fontSize) {
        requireRange("Розмір шрифту", fontSize, MIN_FONT_SIZE, MAX_FONT_SIZE);
        if (this.fontSize != fontSize) {
            this.fontSize = fontSize;
            fireChanged();
        }
    }

    public int getBackgroundRgb() {
        return backgroundRgb;
    }

    public void setBackgroundRgb(int backgroundRgb) {
        requireRgb(backgroundRgb);
        if (this.backgroundRgb != backgroundRgb) {
            this.backgroundRgb = backgroundRgb;
            fireChanged();
        }
    }

    public int getWindowWidth() {
        return windowWidth;
    }

    public int getWindowHeight() {
        return windowHeight;
    }

    /** Задає розмір вікна одним сповіщенням. */
    public void setWindowSize(int width, int height) {
        requireRange("Ширина вікна", width, MIN_WINDOW_WIDTH, MAX_WINDOW_WIDTH);
        requireRange("Висота вікна", height, MIN_WINDOW_HEIGHT, MAX_WINDOW_HEIGHT);
        if (windowWidth != width || windowHeight != height) {
            windowWidth = width;
            windowHeight = height;
            fireChanged();
        }
    }

    /** Шлях до оболонки або {@code null} — автовизначення. */
    public String getShellPath() {
        return shellPath;
    }

    public void setShellPath(String shellPath) {
        if (!Objects.equals(this.shellPath, shellPath)) {
            this.shellPath = shellPath;
            fireChanged();
        }
    }

    /** Початковий каталог сесій або {@code null} — домашній. */
    public String getStartDir() {
        return startDir;
    }

    public void setStartDir(String startDir) {
        if (!Objects.equals(this.startDir, startDir)) {
            this.startDir = startDir;
            fireChanged();
        }
    }

    /** Колір виду лексем. */
    public int getSyntaxColor(TokenKind kind) {
        return syntaxColors.get(kind);
    }

    public void setSyntaxColor(TokenKind kind, int rgb) {
        putSyntaxColors(Map.of(kind, rgb));
    }

    /** Оновлює кольори вказаних видів одним сповіщенням; решта видів не змінюється. */
    public void putSyntaxColors(Map<TokenKind, Integer> colors) {
        colors.values().forEach(ProfileSettings::requireRgb);
        Map<TokenKind, Integer> before = new EnumMap<>(syntaxColors);
        syntaxColors.putAll(colors);
        if (!before.equals(syntaxColors)) {
            fireChanged();
        }
    }

    /** Знімок кольорів усіх видів лексем. */
    public Map<TokenKind, Integer> getSyntaxColors() {
        return Collections.unmodifiableMap(new EnumMap<>(syntaxColors));
    }

    private void copyValuesFrom(ProfileSettings other) {
        id = other.id;
        name = other.name;
        themeId = other.themeId;
        fontFamily = other.fontFamily;
        fontSize = other.fontSize;
        backgroundRgb = other.backgroundRgb;
        windowWidth = other.windowWidth;
        windowHeight = other.windowHeight;
        shellPath = other.shellPath;
        startDir = other.startDir;
        syntaxColors.clear();
        syntaxColors.putAll(other.syntaxColors);
    }

    private void fireChanged() {
        listeners.forEach(listener -> listener.accept(this));
    }

    private static void requireRgb(int rgb) {
        requireRange("Колір", rgb, 0, MAX_RGB);
    }

    private static void requireRange(String what, int value, int min, int max) {
        if (value < min || value > max) {
            throw new IllegalArgumentException(what + " поза межами " + min + ".." + max + ": " + value);
        }
    }
}
