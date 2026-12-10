package ua.kpi.trpz.psterm.client.command;

import ua.kpi.trpz.psterm.client.highlight.TokenKind;
import ua.kpi.trpz.psterm.client.model.ProfileSettings;

/** Зміна кольору одного виду лексем. */
public final class SetTokenColorCommand implements UndoableCommand {

    private final ProfileSettings settings;
    private final TokenKind kind;
    private final int rgb;
    private int previous;

    public SetTokenColorCommand(ProfileSettings settings, TokenKind kind, int rgb) {
        this.settings = settings;
        this.kind = kind;
        this.rgb = rgb;
    }

    @Override
    public void execute() {
        previous = settings.getSyntaxColor(kind);
        settings.setSyntaxColor(kind, rgb);
    }

    @Override
    public void undo() {
        settings.setSyntaxColor(kind, previous);
    }

    @Override
    public String description() {
        return "Колір " + kind;
    }
}
