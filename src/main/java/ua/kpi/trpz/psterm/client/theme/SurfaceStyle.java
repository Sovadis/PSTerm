package ua.kpi.trpz.psterm.client.theme;

/** Кольори поверхні терміналу (RGB). */
public record SurfaceStyle(int background, int foreground, int selection, int caret,
                           int errorForeground, int infoForeground) {
}
