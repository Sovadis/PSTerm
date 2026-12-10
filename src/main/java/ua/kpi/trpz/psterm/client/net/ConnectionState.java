package ua.kpi.trpz.psterm.client.net;

/** Стан з'єднання клієнта із сервером. */
public enum ConnectionState {
    /** Канал відкрито, але {@code hello} ще не виконано. */
    CONNECTED,
    /** Токен прийнято, сервер готовий виконувати запити. */
    AUTHENTICATED,
    /** Канал закрито (клієнтом або через втрату зв'язку). */
    DISCONNECTED
}
