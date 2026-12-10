package ua.kpi.trpz.psterm.client.ui;

import ua.kpi.trpz.psterm.client.interpreter.UiContext;

/** Що панелі й вкладки очікують від вікна, у якому вони розміщені. */
interface PaneHost {

    /** Контекст виконання службових команд {@code :…}. */
    UiContext uiContext();

    /** Панель отримала фокус або ввела команду: вона стає активною. */
    void paneFocused(TerminalPanel panel);

    /** У панелі змінився каталог або стан. */
    void paneChanged(TerminalPanel panel);

    /** Структура вкладок і панелей змінилась (потрібно зберегти розкладку). */
    void layoutChanged();

    /** Остання вкладка закрита. */
    void tabsEmpty();

    /** Показує користувачу помилку, яку неможливо вивести в панелі. */
    void reportError(String message);
}
