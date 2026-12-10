package ua.kpi.trpz.psterm.client.command;

import ua.kpi.trpz.psterm.client.model.ProfileSettings;
import ua.kpi.trpz.psterm.client.theme.ThemeFactory;

/** Застосування теми: ідентифікатор, фон і палітра беруться з фабрики; кастомні кольори замінюються. */
public final class ApplyThemeCommand implements UndoableCommand {

    private final ProfileSettings settings;
    private final ThemeFactory theme;
    private ProfileSettings before;

    public ApplyThemeCommand(ProfileSettings settings, ThemeFactory theme) {
        this.settings = settings;
        this.theme = theme;
    }

    @Override
    public void execute() {
        before = settings.copy();
        ProfileSettings after = settings.copy();
        after.setThemeId(theme.id());
        after.setBackgroundRgb(theme.createSurface().background());
        after.putSyntaxColors(theme.createPalette().rgb());
        settings.assignFrom(after);
    }

    @Override
    public void undo() {
        settings.assignFrom(before);
    }

    @Override
    public String description() {
        return "Тема «" + theme.displayName() + "»";
    }
}
