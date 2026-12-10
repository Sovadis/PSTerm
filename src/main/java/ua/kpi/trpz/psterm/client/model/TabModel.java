package ua.kpi.trpz.psterm.client.model;

import java.util.Objects;

/** Вкладка: заголовок і дерево панелей. */
public record TabModel(String title, PaneNode root) {

    public TabModel {
        Objects.requireNonNull(title);
        Objects.requireNonNull(root);
    }
}
