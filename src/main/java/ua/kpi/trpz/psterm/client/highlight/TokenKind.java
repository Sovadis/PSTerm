package ua.kpi.trpz.psterm.client.highlight;

/** Вид лексеми PowerShell, для якого налаштовується колір. */
public enum TokenKind {
    COMMAND,
    PARAMETER,
    VARIABLE,
    STRING,
    NUMBER,
    COMMENT,
    OPERATOR,
    KEYWORD,
    TYPE,
    PATH,
    /** Решта тексту, яку не віднесено до жодного виду. */
    PLAIN
}
