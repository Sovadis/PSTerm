package ua.kpi.trpz.psterm.server.session;

import ua.kpi.trpz.psterm.protocol.dto.StreamKind;

/** Приймач виводу команди. */
@FunctionalInterface
public interface OutputSink {

    void accept(StreamKind stream, String text);
}
