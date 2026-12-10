package ua.kpi.trpz.psterm.client.interpreter;

import ua.kpi.trpz.psterm.client.highlight.TokenKind;

/** Дії інтерфейсу, доступні службовим командам; реалізується UI (у тестах — фейком). */
public interface UiContext {

    /** Застосовує тему за ідентифікатором. */
    void applyTheme(String id);

    /** Змінює колір виду лексем. */
    void setTokenColor(TokenKind kind, int rgb);

    /** Змінює колір фону. */
    void setBackground(int rgb);

    /** Змінює розмір шрифту. */
    void setFontSize(int size);

    /** Змінює розмір вікна. */
    void setWindowSize(int width, int height);

    /** Відкриває нову вкладку. */
    void newTab();

    /** Розділяє активну панель (горизонтально — частини одна під одною, інакше — поруч). */
    void split(boolean horizontal);

    /** Закриває активну панель. */
    void closePane();

    /** Очищає вивід активної панелі. */
    void clearOutput();

    /** Показує історію команд активної панелі. */
    void showHistory();

    /** Показує довідку. */
    void showHelp();

    /** Друкує інформаційний текст в активній панелі. */
    void print(String text);
}
