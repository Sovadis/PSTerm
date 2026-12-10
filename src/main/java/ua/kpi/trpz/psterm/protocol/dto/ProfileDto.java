package ua.kpi.trpz.psterm.protocol.dto;

import java.util.Map;

/**
 * Профіль налаштувань терміналу. Ключі {@code syntaxColors} — імена видів токенів
 * (COMMAND, PARAMETER, VARIABLE, STRING, NUMBER, COMMENT, OPERATOR, KEYWORD, TYPE, PATH), значення — RGB.
 */
public record ProfileDto(Long id, String name, String theme, String fontFamily, int fontSize, int backgroundRgb,
                         int windowWidth, int windowHeight, String shellPath, String startDir, boolean isDefault,
                         Map<String, Integer> syntaxColors) {
}
