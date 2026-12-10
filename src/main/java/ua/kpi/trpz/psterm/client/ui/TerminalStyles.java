package ua.kpi.trpz.psterm.client.ui;

import java.awt.Color;
import java.awt.Font;
import javax.swing.text.AttributeSet;
import javax.swing.text.SimpleAttributeSet;
import javax.swing.text.StyleConstants;
import ua.kpi.trpz.psterm.client.highlight.TokenKind;
import ua.kpi.trpz.psterm.client.model.ProfileSettings;
import ua.kpi.trpz.psterm.client.theme.PromptStyle;
import ua.kpi.trpz.psterm.client.theme.SurfaceStyle;
import ua.kpi.trpz.psterm.client.theme.ThemeRegistry;
import ua.kpi.trpz.psterm.protocol.dto.StreamKind;

/**
 * Стилі тексту терміналу, обчислені з профілю й теми. Кожен фрагмент документа позначений «роллю»
 * (потік виводу, підказка або вид лексеми введення), тому після зміни налаштувань колір відновлюється за роллю.
 */
final class TerminalStyles {

    /** Ключ атрибута з роллю фрагмента. */
    static final String ROLE = "psterm.role";

    /** Ролі фрагментів, що не є лексемами введення. */
    enum Role {
        STDOUT, STDERR, INFO, PROMPT, CWD
    }

    private final ProfileSettings settings;

    TerminalStyles(ProfileSettings settings) {
        this.settings = settings;
    }

    static Role roleOf(StreamKind stream) {
        return switch (stream) {
            case STDOUT -> Role.STDOUT;
            case STDERR -> Role.STDERR;
            case INFO -> Role.INFO;
        };
    }

    /** Атрибути (шрифт, колір, роль) для фрагмента з вказаною роллю: {@link Role} або {@link TokenKind}. */
    AttributeSet attributes(Object role) {
        SimpleAttributeSet attributes = new SimpleAttributeSet();
        StyleConstants.setFontFamily(attributes, settings.getFontFamily());
        StyleConstants.setFontSize(attributes, settings.getFontSize());
        StyleConstants.setForeground(attributes, new Color(rgb(role)));
        attributes.addAttribute(ROLE, role);
        return attributes;
    }

    /** Колір фрагмента з вказаною роллю (RGB). */
    int rgb(Object role) {
        SurfaceStyle surface = surface();
        PromptStyle prompt = ThemeRegistry.get(settings.getThemeId()).createPrompt();
        if (role instanceof TokenKind kind) {
            return settings.getSyntaxColor(kind);
        }
        return switch ((Role) role) {
            case STDOUT -> surface.foreground();
            case STDERR -> surface.errorForeground();
            case INFO -> surface.infoForeground();
            case PROMPT -> prompt.promptRgb();
            case CWD -> prompt.cwdRgb();
        };
    }

    SurfaceStyle surface() {
        return ThemeRegistry.get(settings.getThemeId()).createSurface();
    }

    /** Колір фону: заданий у профілі (може відрізнятися від фону теми). */
    Color background() {
        return new Color(settings.getBackgroundRgb());
    }

    Font font() {
        return new Font(settings.getFontFamily(), Font.PLAIN, settings.getFontSize());
    }
}
