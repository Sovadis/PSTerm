package ua.kpi.trpz.psterm.client.model;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.function.UnaryOperator;

/** Розділення області на дві частини; ratio — частка першої частини. */
public record SplitNode(Orientation orientation, double ratio, PaneNode first, PaneNode second) implements PaneNode {

    /** Напрям розділювача: {@code h} — горизонтальний (частини одна під одною), {@code v} — вертикальний (поруч). */
    public enum Orientation {
        HORIZONTAL("h"),
        VERTICAL("v");

        private final String code;

        Orientation(String code) {
            this.code = code;
        }

        /** Код для JSON: «h» або «v». */
        public String code() {
            return code;
        }

        /** Напрям за кодом; для невідомого коду — {@link IllegalArgumentException}. */
        public static Orientation fromCode(String code) {
            for (Orientation orientation : values()) {
                if (orientation.code.equals(code)) {
                    return orientation;
                }
            }
            throw new IllegalArgumentException("Невідомий напрям розділення: " + code);
        }
    }

    public SplitNode {
        Objects.requireNonNull(orientation);
        Objects.requireNonNull(first);
        Objects.requireNonNull(second);
        if (!(ratio > 0 && ratio < 1)) {
            throw new IllegalArgumentException("Частка розділення має бути в інтервалі (0; 1): " + ratio);
        }
    }

    @Override
    public List<LeafNode> leaves() {
        List<LeafNode> all = new ArrayList<>(first.leaves());
        all.addAll(second.leaves());
        return List.copyOf(all);
    }

    @Override
    public PaneNode mapLeaves(UnaryOperator<LeafNode> mapper) {
        return new SplitNode(orientation, ratio, first.mapLeaves(mapper), second.mapLeaves(mapper));
    }
}
