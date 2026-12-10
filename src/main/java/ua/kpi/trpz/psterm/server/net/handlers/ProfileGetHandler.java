package ua.kpi.trpz.psterm.server.net.handlers;

import java.util.NoSuchElementException;
import ua.kpi.trpz.psterm.protocol.Message;
import ua.kpi.trpz.psterm.protocol.dto.Requests;
import ua.kpi.trpz.psterm.server.net.ConnectionContext;
import ua.kpi.trpz.psterm.server.net.RequestHandler;
import ua.kpi.trpz.psterm.server.store.ProfileRepository;

/** {@code profile.get}: профіль за id, а без id — профіль за замовчуванням. */
public final class ProfileGetHandler implements RequestHandler {

    private final ProfileRepository profiles;

    public ProfileGetHandler(ProfileRepository profiles) {
        this.profiles = profiles;
    }

    @Override
    public Object handle(ConnectionContext context, Message request) {
        Long id = request.payloadAs(Requests.ProfileGet.class).id();
        return id == null ? profiles.getDefault()
                : profiles.get(id).orElseThrow(() -> new NoSuchElementException("Профіль не знайдено: " + id));
    }
}
