package ua.kpi.trpz.psterm.client.ui;

import javax.swing.text.Document;
import javax.swing.text.Element;

/** Обмеження розміру документа виводу: найстаріші рядки обрізаються пакетом, а не по одному. */
final class OutputTrimmer {

    private OutputTrimmer() {
    }

    /**
     * Зміщення, до якого слід видалити початок документа, або 0, якщо рядків не більше {@code maxLines}.
     * Після обрізання лишається {@code maxLines} мінус десята частина ліміту, щоб не обрізати на кожен фрагмент.
     */
    static int trimOffset(Document document, int maxLines) {
        Element root = document.getDefaultRootElement();
        int lines = root.getElementCount();
        if (lines <= maxLines) {
            return 0;
        }
        int keep = maxLines - maxLines / 10;
        return root.getElement(lines - keep - 1).getEndOffset();
    }
}
