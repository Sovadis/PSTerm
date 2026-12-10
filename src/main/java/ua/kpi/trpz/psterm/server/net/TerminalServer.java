package ua.kpi.trpz.psterm.server.net;

import java.io.IOException;
import java.net.InetAddress;
import java.net.ServerSocket;
import java.net.Socket;
import java.util.HashMap;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.ScheduledFuture;
import java.util.concurrent.TimeUnit;
import ua.kpi.trpz.psterm.protocol.JsonCodec;
import ua.kpi.trpz.psterm.protocol.MessageTypes;
import ua.kpi.trpz.psterm.server.app.ServerConfig;
import ua.kpi.trpz.psterm.server.app.ServerInfoFile;
import ua.kpi.trpz.psterm.server.exec.CommandClassifier;
import ua.kpi.trpz.psterm.server.exec.ExecutableStrategy;
import ua.kpi.trpz.psterm.server.exec.PathResolver;
import ua.kpi.trpz.psterm.server.exec.ShellLocator;
import ua.kpi.trpz.psterm.server.net.handlers.HelloHandler;
import ua.kpi.trpz.psterm.server.net.handlers.PingHandler;
import ua.kpi.trpz.psterm.server.net.handlers.ProfileGetHandler;
import ua.kpi.trpz.psterm.server.net.handlers.ProfileListHandler;
import ua.kpi.trpz.psterm.server.net.handlers.ProfileSaveHandler;
import ua.kpi.trpz.psterm.server.net.handlers.SessionAttachHandler;
import ua.kpi.trpz.psterm.server.net.handlers.SessionCancelHandler;
import ua.kpi.trpz.psterm.server.net.handlers.SessionCloseHandler;
import ua.kpi.trpz.psterm.server.net.handlers.SessionCreateHandler;
import ua.kpi.trpz.psterm.server.net.handlers.SessionExecuteHandler;
import ua.kpi.trpz.psterm.server.net.handlers.SessionHistoryHandler;
import ua.kpi.trpz.psterm.server.net.handlers.SessionListHandler;
import ua.kpi.trpz.psterm.server.net.handlers.ShutdownHandler;
import ua.kpi.trpz.psterm.server.net.handlers.WorkspaceLoadHandler;
import ua.kpi.trpz.psterm.server.net.handlers.WorkspaceSaveHandler;
import ua.kpi.trpz.psterm.server.session.SessionManager;
import ua.kpi.trpz.psterm.server.store.Database;
import ua.kpi.trpz.psterm.server.store.HistoryRepository;
import ua.kpi.trpz.psterm.server.store.ProfileRepository;
import ua.kpi.trpz.psterm.server.store.SessionRecordRepository;
import ua.kpi.trpz.psterm.server.store.WorkspaceRepository;
import ua.kpi.trpz.psterm.transport.TcpTransport;
import ua.kpi.trpz.psterm.transport.Transport;

/**
 * Сервер терміналу: слухає TCP, володіє сесіями й базою даних.
 * Із {@code exitWhenIdle} завершується після відключення останнього клієнта (вбудований режим).
 */
public final class TerminalServer implements AutoCloseable {

    public static final String SERVER_VERSION = "1.0";
    public static final int MAX_CONNECTIONS = 16;

    private static final System.Logger LOG = System.getLogger(TerminalServer.class.getName());
    private static final long IDLE_AFTER_DISCONNECT_SECONDS = 5;
    private static final long IDLE_BEFORE_FIRST_CLIENT_SECONDS = 30;

    private final ServerConfig config;
    private final Database database;
    private final SessionManager sessions;
    private final RequestRouter router;
    private final Set<ClientConnection> connections = ConcurrentHashMap.newKeySet();
    private final CountDownLatch terminated = new CountDownLatch(1);
    private final ScheduledExecutorService scheduler =
            Executors.newSingleThreadScheduledExecutor(runnable ->
                    Thread.ofPlatform().daemon().name("idle-timer").unstarted(runnable));
    private ServerSocket serverSocket;
    private ScheduledFuture<?> idleShutdown;
    private boolean stopped;

    public TerminalServer(ServerConfig config) {
        this.config = config;
        this.database = new Database(config.dataDir().resolve("psterm.db"));
        PathResolver pathResolver = PathResolver.system();
        ProfileRepository profiles = new ProfileRepository(database);
        SessionRecordRepository records = new SessionRecordRepository(database);
        HistoryRepository history = new HistoryRepository(database);
        WorkspaceRepository workspaces = new WorkspaceRepository(database);
        this.sessions = new SessionManager(profiles, records, history, new ShellLocator(pathResolver),
                new CommandClassifier(pathResolver), ExecutableStrategy.consoleCharset());
        Map<String, RequestHandler> handlers = new HashMap<>();
        handlers.put(MessageTypes.HELLO,
                new HelloHandler(new AuthGuard(config.token()), sessions, SERVER_VERSION, config.dataDir()));
        handlers.put(MessageTypes.SESSION_CREATE, new SessionCreateHandler(sessions));
        handlers.put(MessageTypes.SESSION_ATTACH, new SessionAttachHandler(sessions));
        handlers.put(MessageTypes.SESSION_LIST, new SessionListHandler(sessions));
        handlers.put(MessageTypes.SESSION_EXECUTE, new SessionExecuteHandler(sessions));
        handlers.put(MessageTypes.SESSION_CANCEL, new SessionCancelHandler(sessions));
        handlers.put(MessageTypes.SESSION_CLOSE, new SessionCloseHandler(sessions));
        handlers.put(MessageTypes.SESSION_HISTORY, new SessionHistoryHandler(records, history));
        handlers.put(MessageTypes.PROFILE_LIST, new ProfileListHandler(profiles));
        handlers.put(MessageTypes.PROFILE_GET, new ProfileGetHandler(profiles));
        handlers.put(MessageTypes.PROFILE_SAVE, new ProfileSaveHandler(profiles));
        handlers.put(MessageTypes.WORKSPACE_LOAD, new WorkspaceLoadHandler(workspaces));
        handlers.put(MessageTypes.WORKSPACE_SAVE, new WorkspaceSaveHandler(workspaces));
        handlers.put(MessageTypes.SERVER_PING, new PingHandler());
        handlers.put(MessageTypes.SERVER_SHUTDOWN,
                new ShutdownHandler(this::stopAsync));
        this.router = new RequestRouter(handlers);
    }

    /** Відкриває порт, публікує {@code server.json} і починає приймати підключення. */
    public void start() throws IOException {
        serverSocket = new ServerSocket(config.port(), 50, InetAddress.getByName(config.host()));
        ServerInfoFile.write(config.dataDir(),
                new ServerInfoFile.Info(config.host(), port(), config.token(), ProcessHandle.current().pid()));
        Thread.ofPlatform().daemon().name("server-warmup").start(sessions::defaultShell);
        Thread.ofPlatform().daemon().name("server-accept").start(this::acceptLoop);
        if (config.exitWhenIdle()) {
            scheduleIdleShutdown(IDLE_BEFORE_FIRST_CLIENT_SECONDS);
        }
    }

    public int port() {
        return serverSocket.getLocalPort();
    }

    /** Обслуговує клієнта через довільний транспорт (наприклад, in-memory канал). */
    public void serve(Transport transport) {
        ClientConnection connection = new ClientConnection(transport, router, this::unregister);
        register(connection);
        connection.start();
    }

    /** Чекає завершення сервера. */
    public void awaitTermination() throws InterruptedException {
        terminated.await();
    }

    public boolean awaitTermination(long timeout, TimeUnit unit) throws InterruptedException {
        return terminated.await(timeout, unit);
    }

    /** Зупиняє сервер: закриває з'єднання і сесії та прибирає {@code server.json}. */
    public void stop() {
        synchronized (this) {
            if (stopped) {
                return;
            }
            stopped = true;
        }
        scheduler.shutdownNow();
        try {
            if (serverSocket != null) {
                serverSocket.close();
            }
        } catch (IOException e) {
            LOG.log(System.Logger.Level.DEBUG, "Помилка закриття серверного сокета", e);
        }
        connections.forEach(ClientConnection::close);
        sessions.close();
        database.close();
        ServerInfoFile.delete(config.dataDir());
        terminated.countDown();
    }

    @Override
    public void close() {
        stop();
    }

    private void stopAsync() {
        Thread.ofPlatform().daemon().name("server-stop").start(this::stop);
    }

    private void acceptLoop() {
        while (!serverSocket.isClosed()) {
            try {
                Socket socket = serverSocket.accept();
                if (connections.size() >= MAX_CONNECTIONS) {
                    socket.close();
                    continue;
                }
                serve(new TcpTransport(socket, JsonCodec.MAX_REQUEST_LENGTH));
            } catch (IOException e) {
                if (!serverSocket.isClosed()) {
                    LOG.log(System.Logger.Level.WARNING, "Помилка прийому підключення", e);
                }
            }
        }
    }

    private synchronized void register(ClientConnection connection) {
        connections.add(connection);
        cancelIdleShutdown();
    }

    private synchronized void unregister(ClientConnection connection) {
        connections.remove(connection);
        if (config.exitWhenIdle() && connections.isEmpty() && !stopped) {
            scheduleIdleShutdown(IDLE_AFTER_DISCONNECT_SECONDS);
        }
    }

    private void scheduleIdleShutdown(long delaySeconds) {
        cancelIdleShutdown();
        idleShutdown = scheduler.schedule(this::stopAsync, delaySeconds, TimeUnit.SECONDS);
    }

    private void cancelIdleShutdown() {
        if (idleShutdown != null) {
            idleShutdown.cancel(false);
            idleShutdown = null;
        }
    }
}
