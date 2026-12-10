package ua.kpi.trpz.psterm.client.ui;

import static org.junit.jupiter.api.Assertions.assertEquals;

import javax.swing.text.BadLocationException;
import javax.swing.text.Document;
import javax.swing.text.PlainDocument;
import org.junit.jupiter.api.Test;

class OutputTrimmerTest {

    private static Document lines(int count) throws BadLocationException {
        Document document = new PlainDocument();
        StringBuilder text = new StringBuilder();
        for (int i = 1; i <= count; i++) {
            text.append("line ").append(i).append('\n');
        }
        document.insertString(0, text.toString(), null);
        return document;
    }

    @Test
    void documentWithinTheLimitIsNotTrimmed() throws BadLocationException {
        assertEquals(0, OutputTrimmer.trimOffset(lines(99), 100));
    }

    @Test
    void trimmingKeepsNinetyPercentOfTheLimit() throws BadLocationException {
        Document document = lines(150);

        int cut = OutputTrimmer.trimOffset(document, 100);
        document.remove(0, cut);

        // 150 рядків і порожній хвіст після останнього \n: лишається 90 елементів
        assertEquals(90, document.getDefaultRootElement().getElementCount());
        assertEquals("line 62\n", document.getText(0, 8));
    }

    @Test
    void trimmingCutsOnlyWholeLines() throws BadLocationException {
        Document document = lines(30);

        int cut = OutputTrimmer.trimOffset(document, 20);

        assertEquals('\n', document.getText(cut - 1, 1).charAt(0));
    }
}
