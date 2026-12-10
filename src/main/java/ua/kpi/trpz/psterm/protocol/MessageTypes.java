package ua.kpi.trpz.psterm.protocol;

/** Імена типів запитів і подій протоколу. */
public final class MessageTypes {

    public static final int PROTOCOL_VERSION = 1;

    /** Тип відповіді на рядок, який не вдалося розібрати як запит. */
    public static final String ERROR = "error";

    public static final String HELLO = "hello";
    public static final String SESSION_CREATE = "session.create";
    public static final String SESSION_ATTACH = "session.attach";
    public static final String SESSION_LIST = "session.list";
    public static final String SESSION_EXECUTE = "session.execute";
    public static final String SESSION_CANCEL = "session.cancel";
    public static final String SESSION_CLOSE = "session.close";
    public static final String SESSION_HISTORY = "session.history";
    public static final String PROFILE_LIST = "profile.list";
    public static final String PROFILE_GET = "profile.get";
    public static final String PROFILE_SAVE = "profile.save";
    public static final String WORKSPACE_LOAD = "workspace.load";
    public static final String WORKSPACE_SAVE = "workspace.save";
    public static final String SERVER_PING = "server.ping";
    public static final String SERVER_SHUTDOWN = "server.shutdown";

    public static final String EVENT_OUTPUT = "output";
    public static final String EVENT_COMMAND_FINISHED = "commandFinished";
    public static final String EVENT_SESSION_CLOSED = "sessionClosed";
    public static final String EVENT_HOST_RESTARTED = "hostRestarted";

    private MessageTypes() {
    }
}
