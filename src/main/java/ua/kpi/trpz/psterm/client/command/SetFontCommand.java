package ua.kpi.trpz.psterm.client.command;

import ua.kpi.trpz.psterm.client.model.ProfileSettings;

/** Зміна родини та розміру шрифту. */
public final class SetFontCommand implements UndoableCommand {

    private final ProfileSettings settings;
    private final String family;
    private final int size;
    private String previousFamily;
    private int previousSize;

    public SetFontCommand(ProfileSettings settings, String family, int size) {
        this.settings = settings;
        this.family = family;
        this.size = size;
    }

    @Override
    public void execute() {
        previousFamily = settings.getFontFamily();
        previousSize = settings.getFontSize();
        settings.setFontFamily(family);
        settings.setFontSize(size);
    }

    @Override
    public void undo() {
        settings.setFontFamily(previousFamily);
        settings.setFontSize(previousSize);
    }

    @Override
    public String description() {
        return "Шрифт " + family + ", " + size;
    }
}
