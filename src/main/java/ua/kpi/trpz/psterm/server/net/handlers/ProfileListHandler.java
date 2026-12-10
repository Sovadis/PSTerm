package ua.kpi.trpz.psterm.server.net.handlers;

import ua.kpi.trpz.psterm.protocol.Message;
import ua.kpi.trpz.psterm.protocol.dto.Responses;
import ua.kpi.trpz.psterm.server.net.ConnectionContext;
import ua.kpi.trpz.psterm.server.net.RequestHandler;
import ua.kpi.trpz.psterm.server.store.ProfileRepository;

/** {@code profile.list}: усі профілі налаштувань. */
public final class ProfileListHandler implements RequestHandler {

    private final ProfileRepository profiles;

    public ProfileListHandler(ProfileRepository profiles) {
        this.profiles = profiles;
    }

    @Override
    public Object handle(ConnectionContext context, Message request) {
        return new Responses.ProfileList(profiles.list());
    }
}
