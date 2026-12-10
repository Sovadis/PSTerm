package ua.kpi.trpz.psterm.client.model;

import java.util.List;
import java.util.Objects;
import java.util.function.UnaryOperator;

/** Панель терміналу, прив'язана до сесії сервера. */
public record LeafNode(String sessionId, String cwd) implements PaneNode {

    public LeafNode {
        Objects.requireNonNull(sessionId);
        Objects.requireNonNull(cwd);
    }

    @Override
    public List<LeafNode> leaves() {
        return List.of(this);
    }

    @Override
    public PaneNode mapLeaves(UnaryOperator<LeafNode> mapper) {
        return mapper.apply(this);
    }
}
