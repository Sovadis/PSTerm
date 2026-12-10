package ua.kpi.trpz.psterm.client.highlight;

/** Лексема рядка: вид і діапазон символів [start, end). */
public record Token(TokenKind kind, int start, int end) {
}
