package ua.kpi.trpz.psterm.client.command;

import ua.kpi.trpz.psterm.client.model.ProfileSettings;

/** Зміна розміру вікна. */
public final class SetWindowSizeCommand implements UndoableCommand {

    private final ProfileSettings settings;
    private final int width;
    private final int height;
    private int previousWidth;
    private int previousHeight;

    public SetWindowSizeCommand(ProfileSettings settings, int width, int height) {
        this.settings = settings;
        this.width = width;
        this.height = height;
    }

    @Override
    public void execute() {
        previousWidth = settings.getWindowWidth();
        previousHeight = settings.getWindowHeight();
        settings.setWindowSize(width, height);
    }

    @Override
    public void undo() {
        settings.setWindowSize(previousWidth, previousHeight);
    }

    @Override
    public String description() {
        return "Розмір вікна " + width + "×" + height;
    }
}
