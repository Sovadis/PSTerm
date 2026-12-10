package ua.kpi.trpz.psterm.server.net;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;

/** Перевіряє токен, який клієнт надсилає в {@code hello}. */
public final class AuthGuard {

    private final byte[] token;

    public AuthGuard(String token) {
        this.token = token.getBytes(StandardCharsets.UTF_8);
    }

    /** Порівняння за сталий час, щоб не розкривати токен за часом відповіді. */
    public boolean accepts(String candidate) {
        return candidate != null && MessageDigest.isEqual(token, candidate.getBytes(StandardCharsets.UTF_8));
    }
}
