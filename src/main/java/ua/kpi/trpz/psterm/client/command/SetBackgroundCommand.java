package ua.kpi.trpz.psterm.client.command;

import ua.kpi.trpz.psterm.client.model.ProfileSettings;

/** Зміна кольору фону. */
public final class SetBackgroundCommand implements UndoableCommand {

    private final ProfileSettings settings;
    private final int rgb;
    private int previous;

    public SetBackgroundCommand(ProfileSettings settings, int rgb) {
        this.settings = settings;
        this.rgb = rgb;
    }

    @Override
    public void execute() {
        previous = settings.getBackgroundRgb();
        settings.setBackgroundRgb(rgb);
    }

    @Override
    public void undo() {
        settings.setBackgroundRgb(previous);
    }

    @Override
    public String description() {
        return "Колір фону";
    }
}
