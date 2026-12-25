package org.ull.esit.server;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpHandler;
import org.ull.esit.model.Appliance;
import org.ull.esit.model.ApplianceSnapshot;
import org.ull.esit.model.OperatingState;
import org.ull.esit.model.SensorReading;
import org.ull.esit.server.ApiModels.ApplianceResponse;
import org.ull.esit.server.ApiModels.ErrorResponse;
import org.ull.esit.server.ApiModels.ReadingResponse;
import org.ull.esit.server.ApiModels.RegisterApplianceRequest;
import org.ull.esit.server.ApiModels.TelemetryRequest;
import org.ull.esit.service.ApplianceAlreadyExistsException;
import org.ull.esit.service.ApplianceNotFoundException;
import org.ull.esit.service.ApplianceService;

import java.io.IOException;
import java.io.OutputStream;
import java.lang.System.Logger;
import java.lang.System.Logger.Level;
import java.time.Instant;
import java.time.format.DateTimeParseException;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;

public final class ApplianceHttpHandler implements HttpHandler {

    private static final Logger LOGGER = System.getLogger(ApplianceHttpHandler.class.getName());
    private static final String BASE_PATH = "/api/appliances";

    private final ApplianceService service;
    private final ObjectMapper mapper;

    public ApplianceHttpHandler(ApplianceService service, ObjectMapper mapper) {
        if (service == null) {
            throw new IllegalArgumentException("service is required");
        }
        if (mapper == null) {
            throw new IllegalArgumentException("mapper is required");
        }
        this.service = service;
        this.mapper = mapper;
    }

    @Override
    public void handle(HttpExchange exchange) throws IOException {
        try {
            route(exchange);
        } catch (IllegalArgumentException exception) {
            sendError(exchange, 400, exception.getMessage());
        } catch (JsonProcessingException exception) {
            sendError(exchange, 400, "Invalid JSON request body");
        } catch (ApplianceNotFoundException exception) {
            sendError(exchange, 404, exception.getMessage());
        } catch (ApplianceAlreadyExistsException exception) {
            sendError(exchange, 409, exception.getMessage());
        } catch (RuntimeException exception) {
            LOGGER.log(Level.ERROR, "Unexpected error while handling an HTTP request", exception);
            sendError(exchange, 500, "Internal server error");
        } finally {
            exchange.close();
        }
    }

    private void route(HttpExchange exchange) throws IOException {
        String path = exchange.getRequestURI().getPath();
        if (!path.equals(BASE_PATH) && !path.startsWith(BASE_PATH + "/")) {
            sendError(exchange, 404, "Endpoint not found");
            return;
        }
        List<String> segments = pathSegments(path);
        if (segments.isEmpty()) {
            handleCollection(exchange);
        } else if (segments.size() == 1) {
            handleAppliance(exchange, segments.getFirst());
        } else if (segments.size() == 2 && "telemetry".equals(segments.get(1))) {
            handleTelemetry(exchange, segments.getFirst());
        } else {
            sendError(exchange, 404, "Endpoint not found");
        }
    }

    private List<String> pathSegments(String path) {
        String remainder = path.substring(BASE_PATH.length());
        return Arrays.stream(remainder.split("/"))
                .filter(segment -> !segment.isEmpty())
                .toList();
    }

    private void handleCollection(HttpExchange exchange) throws IOException {
        String method = exchange.getRequestMethod();
        if ("GET".equals(method)) {
            List<ApplianceResponse> appliances = service.listAppliances().stream()
                    .map(this::toResponse)
                    .toList();
            sendJson(exchange, 200, appliances);
        } else if ("POST".equals(method)) {
            registerAppliance(exchange);
        } else {
            sendError(exchange, 405, "Method not allowed", "GET, POST");
        }
    }

    private void handleAppliance(HttpExchange exchange, String applianceId) throws IOException {
        if (!"GET".equals(exchange.getRequestMethod())) {
            sendError(exchange, 405, "Method not allowed", "GET");
            return;
        }
        ApplianceSnapshot snapshot = service.getAppliance(applianceId)
                .orElseThrow(() -> new ApplianceNotFoundException(applianceId));
        sendJson(exchange, 200, toResponse(snapshot));
    }

    private void handleTelemetry(HttpExchange exchange, String applianceId) throws IOException {
        if (!"POST".equals(exchange.getRequestMethod())) {
            sendError(exchange, 405, "Method not allowed", "POST");
            return;
        }
        TelemetryRequest request = readBody(exchange, TelemetryRequest.class);
        Instant timestamp = parseTimestamp(request.timestamp());
        SensorReading reading = new SensorReading.Builder()
                .applianceId(applianceId)
                .timestamp(timestamp)
                .temperature(request.temperature())
                .powerUsage(request.powerUsage())
                .operatingState(parseOperatingState(request.operatingState()))
                .build();
        service.ingestReading(applianceId, reading);
        sendJson(exchange, 201, toReadingResponse(reading));
    }

    private void registerAppliance(HttpExchange exchange) throws IOException {
        RegisterApplianceRequest request = readBody(exchange, RegisterApplianceRequest.class);
        Appliance.Builder builder = new Appliance.Builder()
                .id(request.id())
                .name(request.name())
                .type(request.type())
                .manufacturer(request.manufacturer())
                .model(request.model())
                .networkAddress(request.networkAddress());
        if (request.sensors() != null) {
            builder.sensors(request.sensors());
        }
        Appliance appliance = builder.build();
        service.registerAppliance(appliance);
        sendJson(exchange, 201, toResponse(new ApplianceSnapshot(appliance, null)));
    }

    private <T> T readBody(HttpExchange exchange, Class<T> bodyType) throws IOException {
        T body = mapper.readValue(exchange.getRequestBody(), bodyType);
        if (body == null) {
            throw new IllegalArgumentException("Request body is required");
        }
        return body;
    }

    private Instant parseTimestamp(String timestamp) {
        if (timestamp == null || timestamp.isBlank()) {
            throw new IllegalArgumentException("timestamp is required");
        }
        try {
            return Instant.parse(timestamp);
        } catch (DateTimeParseException exception) {
            throw new IllegalArgumentException("timestamp must be an ISO-8601 instant", exception);
        }
    }

    private OperatingState parseOperatingState(String operatingState) {
        if (operatingState == null) {
            return null;
        }
        if (operatingState.isBlank()) {
            throw new IllegalArgumentException("operatingState must not be blank when provided");
        }
        try {
            return OperatingState.valueOf(operatingState.trim().toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException exception) {
            throw new IllegalArgumentException(
                    "operatingState must be one of " + Arrays.toString(OperatingState.values()), exception);
        }
    }

    private ApplianceResponse toResponse(ApplianceSnapshot snapshot) {
        Appliance appliance = snapshot.appliance();
        ReadingResponse latestReading = snapshot.latestReading() == null
                ? null
                : toReadingResponse(snapshot.latestReading());
        return new ApplianceResponse(
                appliance.id(),
                appliance.name(),
                appliance.type(),
                appliance.manufacturer(),
                appliance.model(),
                appliance.networkAddress(),
                List.copyOf(appliance.sensors()),
                latestReading);
    }

    private ReadingResponse toReadingResponse(SensorReading reading) {
        return new ReadingResponse(
                reading.applianceId(),
                reading.timestamp().toString(),
                reading.temperature(),
                reading.powerUsage(),
                reading.operatingState() == null ? null : reading.operatingState().name());
    }

    private void sendError(HttpExchange exchange, int status, String message) throws IOException {
        sendError(exchange, status, message, null);
    }

    private void sendError(HttpExchange exchange, int status, String message, String allowedMethods)
            throws IOException {
        if (allowedMethods != null) {
            exchange.getResponseHeaders().set("Allow", allowedMethods);
        }
        String safeMessage = message == null || message.isBlank() ? "Request failed" : message;
        sendJson(exchange, status, new ErrorResponse(safeMessage));
    }

    private void sendJson(HttpExchange exchange, int status, Object body) throws IOException {
        byte[] payload = mapper.writeValueAsBytes(body);
        exchange.getResponseHeaders().set("Content-Type", "application/json; charset=utf-8");
        exchange.sendResponseHeaders(status, payload.length);
        try (OutputStream output = exchange.getResponseBody()) {
            output.write(payload);
        }
    }
}
