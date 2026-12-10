package ua.kpi.trpz.psterm.server.exec;

import java.util.List;
import java.util.NoSuchElementException;

/** Впорядкований перелік стратегій; обирається перша, що підтримує команду. */
public final class ExecutionStrategyRegistry {

    private final List<ExecutionStrategy> strategies;

    public ExecutionStrategyRegistry(List<ExecutionStrategy> strategies) {
        this.strategies = List.copyOf(strategies);
    }

    public ExecutionStrategy select(ParsedCommand command) {
        return strategies.stream()
                .filter(strategy -> strategy.supports(command))
                .findFirst()
                .orElseThrow(() -> new NoSuchElementException("Немає стратегії для " + command));
    }
}
