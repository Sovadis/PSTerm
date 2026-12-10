package ua.kpi.trpz.psterm.protocol.dto;

/** Корисні навантаження запитів клієнта. */
public final class Requests {

    private Requests() {
    }

    public record Hello(String token, String clientName, int protocol) {
    }

    public record CreateSession(Long profileId, String cwd) {
    }

    /** Запит, що стосується однієї сесії (attach, cancel, close). */
    public record SessionRef(String sessionId) {
    }

    public record Execute(String sessionId, String line) {
    }

    public record History(String sessionId, int limit) {
    }

    /** Без {@code id} повертається профіль за замовчуванням. */
    public record ProfileGet(Long id) {
    }

    public record ProfileSave(ProfileDto profile) {
    }

    public record WorkspaceLoad(String name) {
    }
}
