package ua.kpi.trpz.psterm.server.net.handlers;

import ua.kpi.trpz.psterm.protocol.Message;
import ua.kpi.trpz.psterm.protocol.dto.Requests;
import ua.kpi.trpz.psterm.protocol.dto.WorkspaceDto;
import ua.kpi.trpz.psterm.server.net.ConnectionContext;
import ua.kpi.trpz.psterm.server.net.RequestHandler;
import ua.kpi.trpz.psterm.server.store.WorkspaceRepository;

/** {@code workspace.load}: збережена розкладка за іменем (або без розкладки). */
public final class WorkspaceLoadHandler implements RequestHandler {

    private final WorkspaceRepository workspaces;

    public WorkspaceLoadHandler(WorkspaceRepository workspaces) {
        this.workspaces = workspaces;
    }

    @Override
    public Object handle(ConnectionContext context, Message request) {
        String name = Args.requireText(request.payloadAs(Requests.WorkspaceLoad.class).name(), "name");
        return new WorkspaceDto(name, workspaces.load(name).orElse(null));
    }
}
