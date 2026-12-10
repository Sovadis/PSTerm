package ua.kpi.trpz.psterm.client.model;

import java.util.List;
import java.util.function.UnaryOperator;

/** Вузол дерева розкладки вкладки: панель із сесією або розділення на дві частини. */
public sealed interface PaneNode permits LeafNode, SplitNode {

    /** Усі панелі-листи зліва направо (першою — перша частина розділення). */
    List<LeafNode> leaves();

    /** Нове дерево, у якому кожен лист замінено результатом {@code mapper}. */
    PaneNode mapLeaves(UnaryOperator<LeafNode> mapper);
}
