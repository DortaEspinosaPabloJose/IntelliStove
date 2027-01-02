package org.ull.esit.server;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpHandler;
import org.ull.esit.server.ApiModels.ErrorResponse;
import org.ull.esit.server.ApiModels.FlushRequest;
import org.ull.esit.server.ApiModels.FlushResponse;
import org.ull.esit.service.FlushConflictException;
import org.ull.esit.service.FlushResult;
import org.ull.esit.service.MaintenanceService;

import java.io.IOException;
import java.io.OutputStream;
import java.lang.System.Logger;
import java.lang.System.Logger.Level;
import java.nio.charset.StandardCharsets;

/**
 * HTTP handler implementing the {@code /api/admin} endpoint.
 *
 * <p>Supported route:</p>
 * <ul>
 *   <li>{@code POST /api/admin/flush}: removes stored data according to the optional
 *   {@code fullReset} flag in the JSON request body.</li>
 * </ul>
 *
 * <p>The default flush removes telemetry history, latest readings, completed tracking
 * sessions and finished tasks while preserving appliances, active tracking sessions and
 * unfinished tasks. Requesting a full reset returns {@code 409} while active tracking
 * sessions or unfinished tasks exist.</p>
 */
public final class AdminHttpHandler implements HttpHandler {

    private static final Logger LOGGER = System.getLogger(AdminHttpHandler.class.getName());
    private static final String FLUSH_PATH = "/api/admin/flush";

    private final MaintenanceService maintenanceService;
    private final ObjectMapper mapper;

    /**
     * Creates a handler backed by the maintenance service and JSON mapper.
     *
     * @param maintenanceService service performing data flushes; must not be {@code null}
     * @param mapper             mapper used to serialize and deserialize JSON; must not be
     *                           {@code null}
     * @throws IllegalArgumentException if any dependency is {@code null}
     */
    public AdminHttpHandler(MaintenanceService maintenanceService, ObjectMapper mapper) {
        if (maintenanceService == null) {
            throw new IllegalArgumentException("maintenanceService is required");
        }
        if (mapper == null) {
            throw new IllegalArgumentException("mapper is required");
        }
        this.maintenanceService = maintenanceService;
        this.mapper = mapper;
    }

    /**
     * Routes and handles one admin HTTP exchange, closing the exchange when finished.
     *
     * @param exchange the HTTP exchange to handle
     * @throws IOException if writing the response fails
     */
    @Override
    public void handle(HttpExchange exchange) throws IOException {
        try {
            if (!FLUSH_PATH.equals(exchange.getRequestURI().getPath())) {
                sendError(exchange, 404, "Endpoint not found");
                return;
            }
            if (!"POST".equals(exchange.getRequestMethod())) {
                sendError(exchange, 405, "Method not allowed", "POST");
                return;
            }
            boolean fullReset = readFullReset(exchange);
            FlushResult result = maintenanceService.flush(fullReset);
            sendJson(exchange, 200, new FlushResponse(
                    result.fullReset(),
                    result.appliancesRemoved(),
                    result.latestReadingsRemoved(),
                    result.telemetryReadingsRemoved(),
                    result.trackingSessionsRemoved(),
                    result.tasksRemoved()));
        } catch (IllegalArgumentException exception) {
            sendError(exchange, 400, exception.getMessage());
        } catch (JsonProcessingException exception) {
            sendError(exchange, 400, "Invalid JSON request body");
        } catch (FlushConflictException exception) {
            sendError(exchange, 409, exception.getMessage());
        } catch (RuntimeException exception) {
            LOGGER.log(Level.ERROR, "Unexpected error while handling an admin request", exception);
            sendError(exchange, 500, "Internal server error");
        } finally {
            exchange.close();
        }
    }

    private boolean readFullReset(HttpExchange exchange) throws IOException {
        byte[] rawBody = exchange.getRequestBody().readAllBytes();
        String body = new String(rawBody, StandardCharsets.UTF_8).trim();
        if (body.isEmpty()) {
            return false;
        }
        FlushRequest request = mapper.readValue(body, FlushRequest.class);
        return request != null && Boolean.TRUE.equals(request.fullReset());
    }

    private void sendError(HttpExchange exchange, int status, String message) throws IOException {
        sendError(exchange, status, message, null);
    }

    private void sendError(
            HttpExchange exchange, int status, String message, String allowedMethods)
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
