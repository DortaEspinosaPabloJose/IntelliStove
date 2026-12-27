package org.ull.esit.server;

import com.fasterxml.jackson.annotation.JsonInclude;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.json.JsonMapper;
import com.sun.net.httpserver.HttpServer;
import org.ull.esit.observer.ApplianceEventPublisher;
import org.ull.esit.observer.InMemoryTelemetryStore;
import org.ull.esit.repository.InMemoryApplianceRepository;
import org.ull.esit.repository.InMemoryTaskRepository;
import org.ull.esit.repository.InMemoryUsageSessionRepository;
import org.ull.esit.service.ApplianceService;
import org.ull.esit.service.TaskService;
import org.ull.esit.service.UsageTrackingService;

import java.io.IOException;
import java.net.InetSocketAddress;
import java.time.Clock;
import java.util.concurrent.Executors;
import java.util.concurrent.ExecutorService;

/**
 * Bootstrap and lifecycle wrapper for the central server HTTP endpoint.
 *
 * <p>The server wires together the in-memory repositories, telemetry store, event
 * publisher, appliance, task and tracking services, then serves the
 * {@code /api/appliances} API using the JDK HTTP server and a virtual-thread-per-request
 * executor. It also serves the static browser dashboard at {@code /}. JSON responses omit
 * {@code null} properties.</p>
 */
public final class CentralServer implements AutoCloseable {

    private final HttpServer server;
    private final ExecutorService executor;

    /**
     * Creates a server bound to the requested port and wires its dependencies.
     *
     * <p>The server is created but not started; call {@link #start()} to begin accepting
     * requests. Port {@code 0} lets the operating system assign an available port, which
     * can be queried with {@link #getPort()} after creation.</p>
     *
     * @param port the TCP port to bind, or {@code 0} for an ephemeral port
     * @throws IOException if the server cannot bind to the requested port
     */
    public CentralServer(int port) throws IOException {
        InMemoryApplianceRepository repository = new InMemoryApplianceRepository();
        ApplianceEventPublisher publisher = new ApplianceEventPublisher();
        InMemoryTelemetryStore telemetryStore = new InMemoryTelemetryStore();
        publisher.register(telemetryStore);
        Clock clock = Clock.systemUTC();
        ApplianceService service = new ApplianceService(repository, publisher, telemetryStore);
        TaskService taskService = new TaskService(repository, new InMemoryTaskRepository(), clock);
        UsageTrackingService trackingService = new UsageTrackingService(
                repository, telemetryStore, new InMemoryUsageSessionRepository(), clock);

        ObjectMapper mapper = JsonMapper.builder()
                .defaultPropertyInclusion(JsonInclude.Value.construct(
                        JsonInclude.Include.NON_NULL,
                        JsonInclude.Include.NON_NULL))
                .build();
        this.server = HttpServer.create(new InetSocketAddress(port), 0);
        this.server.createContext(
                "/api/appliances",
                new ApplianceHttpHandler(service, taskService, trackingService, mapper));
        this.server.createContext("/", new StaticResourceHandler());
        this.executor = Executors.newVirtualThreadPerTaskExecutor();
        this.server.setExecutor(executor);
    }

    /**
     * Starts accepting and handling HTTP requests.
     */
    public void start() {
        server.start();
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
     * Stops the HTTP server and shuts down its request executor.
     */
    public void stop() {
        server.stop(0);
        executor.shutdownNow();
    }

    /**
     * Stops the server; equivalent to {@link #stop()}.
     */
    @Override
    public void close() {
        stop();
    }
}
