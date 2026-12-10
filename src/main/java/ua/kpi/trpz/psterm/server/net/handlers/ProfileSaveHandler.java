package ua.kpi.trpz.psterm.server.net.handlers;

import ua.kpi.trpz.psterm.protocol.Message;
import ua.kpi.trpz.psterm.protocol.ProtocolException;
import ua.kpi.trpz.psterm.protocol.dto.Requests;
import ua.kpi.trpz.psterm.server.net.ConnectionContext;
import ua.kpi.trpz.psterm.server.net.RequestHandler;
import ua.kpi.trpz.psterm.server.store.ProfileRepository;

/** {@code profile.save}: створює або оновлює профіль після валідації. */
public final class ProfileSaveHandler implements RequestHandler {

    private final ProfileRepository profiles;

    public ProfileSaveHandler(ProfileRepository profiles) {
        this.profiles = profiles;
    }

    @Override
    public Object handle(ConnectionContext context, Message request) {
        var profile = request.payloadAs(Requests.ProfileSave.class).profile();
        if (profile == null) {
            throw ProtocolException.invalidArgument("Поле profile обов'язкове");
        }
        return profiles.save(profile);
    }
}
