package org.ull.esit.server;

import com.fasterxml.jackson.annotation.JsonInclude;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.json.JsonMapper;
import com.sun.net.httpserver.HttpServer;
import org.ull.esit.observer.ApplianceEventPublisher;
import org.ull.esit.repository.ApplianceRepository;
import org.ull.esit.repository.SqliteApplianceRepository;
import org.ull.esit.repository.SqliteDatabase;
import org.ull.esit.repository.SqliteTaskRepository;
import org.ull.esit.repository.SqliteTelemetryRepository;
import org.ull.esit.repository.SqliteUsageSessionRepository;
import org.ull.esit.repository.TaskRepository;
import org.ull.esit.repository.TelemetryRepository;
import org.ull.esit.repository.UsageSessionRepository;
import org.ull.esit.service.ApplianceService;
import org.ull.esit.service.MaintenanceService;
import org.ull.esit.service.RetentionService;
import org.ull.esit.service.TaskService;
import org.ull.esit.service.UsageTrackingService;

import java.io.IOException;
import java.net.InetSocketAddress;
import java.nio.file.Path;
import java.time.Clock;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;

/**
 * Bootstrap and lifecycle wrapper for the central server HTTP endpoint.
 *
 * <p>The server wires together SQLite repositories, the event publisher, appliance, task,
 * tracking, retention and maintenance services, then serves the {@code /api/appliances}
 * and {@code /api/admin} APIs using the JDK HTTP server and a virtual-thread-per-request
 * executor. It also serves the static browser dashboard at {@code /}. JSON responses omit
 * {@code null} properties. A background scheduler periodically removes expired telemetry
 * and finished tasks; closing the server stops the scheduler and closes the database.</p>
 */
public final class CentralServer implements AutoCloseable {

    /** Default persistent database path used when no path is supplied. */
    public static final Path DEFAULT_DATABASE_PATH = Path.of("data", "intellistove.db");

    private static final long RETENTION_INTERVAL_SECONDS = 60;

    private final HttpServer server;
    private final ExecutorService executor;
    private final ScheduledExecutorService retentionScheduler;
    private final SqliteDatabase database;
    private boolean stopped;

    /**
     * Creates a server bound to the requested port using the default database path and the
     * system UTC clock.
     *
     * @param port the TCP port to bind, or {@code 0} for an ephemeral port
     * @throws IOException if the server cannot bind to the requested port
     */
    public CentralServer(int port) throws IOException {
        this(port, DEFAULT_DATABASE_PATH, Clock.systemUTC());
    }

    /**
     * Creates a server bound to the requested port using the supplied database path and the
     * system UTC clock.
     *
     * @param port         the TCP port to bind, or {@code 0} for an ephemeral port
     * @param databasePath file path for the SQLite database, or {@code :memory:}
     * @throws IOException if the server cannot bind to the requested port
     */
    public CentralServer(int port, Path databasePath) throws IOException {
        this(port, databasePath, Clock.systemUTC());
    }

    /**
     * Creates a server bound to the requested port using the supplied database path and
     * clock. The server is created but not started; call {@link #start()} to begin accepting
     * requests. Port {@code 0} lets the operating system assign an available port, which
     * can be queried with {@link #getPort()} after creation.
     *
     * @param port         the TCP port to bind, or {@code 0} for an ephemeral port
     * @param databasePath file path for the SQLite database, or {@code :memory:}
     * @param clock        clock used for server timestamps and retention; must not be
     *                     {@code null}
     * @throws IOException              if the server cannot bind to the requested port
     * @throws IllegalArgumentException if {@code databasePath} or {@code clock} is
     *                                  {@code null}
     */
    public CentralServer(int port, Path databasePath, Clock clock) throws IOException {
        if (databasePath == null) {
            throw new IllegalArgumentException("databasePath is required");
        }
        if (clock == null) {
            throw new IllegalArgumentException("clock is required");
        }
        this.database = new SqliteDatabase(databasePath);
        try {
            ApplianceRepository applianceRepository = new SqliteApplianceRepository(database);
            TelemetryRepository telemetryRepository = new SqliteTelemetryRepository(database);
            UsageSessionRepository sessionRepository = new SqliteUsageSessionRepository(database);
            TaskRepository taskRepository = new SqliteTaskRepository(database);
            ApplianceEventPublisher publisher = new ApplianceEventPublisher();
            RetentionService retentionService = new RetentionService(
                    telemetryRepository, applianceRepository, taskRepository, database, clock);
            ApplianceService service = new ApplianceService(
                    applianceRepository, telemetryRepository, publisher, database,
                    retentionService, clock);
            UsageTrackingService trackingService = new UsageTrackingService(
                    applianceRepository, sessionRepository, database, clock);
            publisher.register(trackingService);
            TaskService taskService = new TaskService(
                    applianceRepository, taskRepository, database, retentionService, clock);
            MaintenanceService maintenanceService = new MaintenanceService(
                    applianceRepository, telemetryRepository, sessionRepository,
                    taskRepository, database);

            ObjectMapper mapper = JsonMapper.builder()
                    .defaultPropertyInclusion(JsonInclude.Value.construct(
                            JsonInclude.Include.NON_NULL,
                            JsonInclude.Include.NON_NULL))
                    .build();
            this.server = HttpServer.create(new InetSocketAddress(port), 0);
            this.server.createContext(
                    "/api/appliances",
                    new ApplianceHttpHandler(service, taskService, trackingService, mapper));
            this.server.createContext(
                    "/api/admin",
                    new AdminHttpHandler(maintenanceService, mapper));
            this.server.createContext("/", new StaticResourceHandler());
            this.executor = Executors.newVirtualThreadPerTaskExecutor();
            this.server.setExecutor(executor);
            this.retentionScheduler = Executors.newSingleThreadScheduledExecutor(runnable -> {
                Thread thread = new Thread(runnable, "intellistove-retention");
                thread.setDaemon(true);
                return thread;
            });
            this.retentionScheduler.scheduleAtFixedRate(
                    () -> purgeExpired(retentionService),
                    RETENTION_INTERVAL_SECONDS,
                    RETENTION_INTERVAL_SECONDS,
                    TimeUnit.SECONDS);
        } catch (RuntimeException | IOException exception) {
            database.close();
            throw exception;
        }
    }

    /**
     * Starts accepting and handling HTTP requests.
     */
    public synchronized void start() {
        if (!stopped) {
            server.start();
        }
    }

    /**
     * Returns the actual port the server is bound to.
     *
     * @return the bound TCP port, which is useful when the server was created with port
     *         {@code 0}
     */
    public int getPort() {
        return server.getAddress().getPort();
    }

    /**
     * Stops the HTTP server, shuts down its request executor and retention scheduler, and
     * closes the database. Calling this method more than once is harmless.
     */
    public synchronized void stop() {
        if (stopped) {
            return;
        }
        stopped = true;
        server.stop(0);
        retentionScheduler.shutdownNow();
        executor.shutdownNow();
        database.close();
    }

    /**
     * Stops the server; equivalent to {@link #stop()}.
     */
    @Override
    public void close() {
        stop();
    }

    private static void purgeExpired(RetentionService retentionService) {
        try {
            retentionService.purgeExpired();
        } catch (RuntimeException exception) {
            System.getLogger(CentralServer.class.getName()).log(
                    System.Logger.Level.WARNING, "Failed to purge expired server data", exception);
        }
    }
}
