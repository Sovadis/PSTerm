package ua.kpi.trpz.psterm.client.ui;

import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Optional;

/** Історія введених рядків панелі з навігацією стрілками ↑/↓; чернетка незавершеного рядка зберігається. */
final class InputHistory {

    static final int LIMIT = 1000;

    private final List<String> entries = new ArrayList<>();
    private int cursor;
    private String draft = "";

    /** Додає рядок (порожні та повтор останнього ігноруються) і скидає навігацію. */
    void add(String line) {
        if (!line.isBlank() && (entries.isEmpty() || !entries.get(entries.size() - 1).equals(line))) {
            entries.add(line);
            if (entries.size() > LIMIT) {
                entries.remove(0);
            }
        }
        cursor = entries.size();
    }

    /** Початкове наповнення (від найстарішого до найновішого). */
    void addAll(Collection<String> lines) {
        lines.forEach(this::add);
    }

    /** Попередній рядок для ↑; {@code current} запам'ятовується як чернетка при першому кроці. */
    Optional<String> previous(String current) {
        if (cursor == entries.size()) {
            draft = current;
        }
        if (cursor == 0) {
            return Optional.empty();
        }
        return Optional.of(entries.get(--cursor));
    }

    /** Наступний рядок для ↓; після останнього повертається чернетка. */
    Optional<String> next() {
        if (cursor >= entries.size()) {
            return Optional.empty();
        }
        cursor++;
        return Optional.of(cursor == entries.size() ? draft : entries.get(cursor));
    }

    /** Копія всіх записів від найстарішого. */
    List<String> entries() {
        return List.copyOf(entries);
    }
}
