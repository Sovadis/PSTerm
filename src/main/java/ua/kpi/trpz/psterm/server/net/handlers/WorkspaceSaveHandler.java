package ua.kpi.trpz.psterm.server.net.handlers;

import ua.kpi.trpz.psterm.protocol.Message;
import ua.kpi.trpz.psterm.protocol.dto.WorkspaceDto;
import ua.kpi.trpz.psterm.server.net.ConnectionContext;
import ua.kpi.trpz.psterm.server.net.RequestHandler;
import ua.kpi.trpz.psterm.server.store.WorkspaceRepository;

/** {@code workspace.save}: зберігає розкладку під іменем. */
public final class WorkspaceSaveHandler implements RequestHandler {

    private final WorkspaceRepository workspaces;

    public WorkspaceSaveHandler(WorkspaceRepository workspaces) {
        this.workspaces = workspaces;
    }

    @Override
    public Object handle(ConnectionContext context, Message request) {
        WorkspaceDto workspace = request.payloadAs(WorkspaceDto.class);
        workspaces.save(Args.requireText(workspace.name(), "name"), Args.requireText(workspace.layoutJson(), "layoutJson"));
        return null;
    }
}
