package org.ull.esit.server;

import com.fasterxml.jackson.annotation.JsonInclude;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.json.JsonMapper;
import com.sun.net.httpserver.HttpServer;
import org.ull.esit.observer.ApplianceEventPublisher;
import org.ull.esit.observer.InMemoryTelemetryStore;
import org.ull.esit.repository.InMemoryApplianceRepository;
import org.ull.esit.service.ApplianceService;

import java.io.IOException;
import java.net.InetSocketAddress;
import java.util.concurrent.Executors;
import java.util.concurrent.ExecutorService;

public final class CentralServer implements AutoCloseable {

    private final HttpServer server;
    private final ExecutorService executor;

    public CentralServer(int port) throws IOException {
        InMemoryApplianceRepository repository = new InMemoryApplianceRepository();
        ApplianceEventPublisher publisher = new ApplianceEventPublisher();
        publisher.register(new InMemoryTelemetryStore());
        ApplianceService service = new ApplianceService(repository, publisher);

        ObjectMapper mapper = JsonMapper.builder()
                .defaultPropertyInclusion(JsonInclude.Value.construct(
                        JsonInclude.Include.NON_NULL,
                        JsonInclude.Include.NON_NULL))
                .build();
        this.server = HttpServer.create(new InetSocketAddress(port), 0);
        this.server.createContext("/api/appliances", new ApplianceHttpHandler(service, mapper));
        this.executor = Executors.newVirtualThreadPerTaskExecutor();
        this.server.setExecutor(executor);
    }

    public void start() {
        server.start();
    }

    public int getPort() {
        return server.getAddress().getPort();
    }

    public void stop() {
        server.stop(0);
        executor.shutdownNow();
    }

    @Override
    public void close() {
        stop();
    }
}
