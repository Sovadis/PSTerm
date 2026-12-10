package ua.kpi.trpz.psterm.testsupport;

import org.junit.jupiter.api.Assumptions;
import ua.kpi.trpz.psterm.server.exec.PathResolver;
import ua.kpi.trpz.psterm.server.exec.ShellLocator;

/** Перевірка наявності PowerShell для інтеграційних тестів. */
public final class TestShell {

    private static final boolean AVAILABLE = detect();

    private TestShell() {
    }

    private static boolean detect() {
        try {
            new ShellLocator(PathResolver.system()).locate(null);
            return true;
        } catch (IllegalStateException e) {
            return false;
        }
    }

    /** Пропускає тест, якщо PowerShell недоступний. */
    public static void assumeAvailable() {
        Assumptions.assumeTrue(AVAILABLE, "PowerShell недоступний");
    }
}
