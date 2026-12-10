package ua.kpi.trpz.psterm.protocol.dto;

/** Фрагмент виводу сесії; {@code seq} зростає в межах сесії. */
public record OutputChunk(long seq, StreamKind stream, String text) {
}
