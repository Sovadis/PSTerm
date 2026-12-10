package ua.kpi.trpz.psterm.client.theme;

/** Абстрактна фабрика теми: створює узгоджене сімейство палітри, поверхні та підказки. */
public interface ThemeFactory {

    /** Короткий ідентифікатор теми (використовується в профілі та команді {@code :theme}). */
    String id();

    /** Назва теми для відображення. */
    String displayName();

    /** Палітра підсвічування синтаксису. */
    SyntaxPalette createPalette();

    /** Кольори поверхні терміналу. */
    SurfaceStyle createSurface();

    /** Кольори підказки введення. */
    PromptStyle createPrompt();
}
