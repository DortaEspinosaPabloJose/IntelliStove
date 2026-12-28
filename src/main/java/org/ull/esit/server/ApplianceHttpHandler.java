package org.ull.esit.server;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpHandler;
import org.ull.esit.model.Appliance;
import org.ull.esit.model.ApplianceCapability;
import org.ull.esit.model.ApplianceSnapshot;
import org.ull.esit.model.ApplianceTask;
import org.ull.esit.model.OperatingState;
import org.ull.esit.model.ScheduledTask;
import org.ull.esit.model.SensorReading;
import org.ull.esit.model.TaskParameters;
import org.ull.esit.model.TaskStatus;
import org.ull.esit.model.TaskType;
import org.ull.esit.model.UsageSessionSummary;
import org.ull.esit.model.UsageTrackingState;
import org.ull.esit.server.ApiModels.ApplianceResponse;
import org.ull.esit.server.ApiModels.CreateTaskRequest;
import org.ull.esit.server.ApiModels.ErrorResponse;
import org.ull.esit.server.ApiModels.ReadingResponse;
import org.ull.esit.server.ApiModels.RegisterApplianceRequest;
import org.ull.esit.server.ApiModels.TaskParametersResponse;
import org.ull.esit.server.ApiModels.TaskResponse;
import org.ull.esit.server.ApiModels.TaskStatusRequest;
import org.ull.esit.server.ApiModels.TelemetryRequest;
import org.ull.esit.server.ApiModels.TrackingResponse;
import org.ull.esit.server.ApiModels.UsageSessionResponse;
import org.ull.esit.service.ApplianceAlreadyExistsException;
import org.ull.esit.service.ApplianceNotFoundException;
import org.ull.esit.service.ApplianceService;
import org.ull.esit.service.InvalidTaskTransitionException;
import org.ull.esit.service.TaskNotFoundException;
import org.ull.esit.service.TaskService;
import org.ull.esit.service.TrackingConflictException;
import org.ull.esit.service.UnsupportedCapabilityException;
import org.ull.esit.service.UsageTrackingService;

import java.io.IOException;
import java.io.OutputStream;
import java.lang.System.Logger;
import java.lang.System.Logger.Level;
import java.time.Instant;
import java.time.format.DateTimeParseException;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;

/**
 * HTTP handler implementing the {@code /api/appliances} JSON API.
 *
 * <p>Supported routes are:</p>
 * <ul>
 *   <li>{@code GET /api/appliances}: list all appliances with their latest readings.</li>
 *   <li>{@code POST /api/appliances}: register a new appliance.</li>
 *   <li>{@code GET /api/appliances/{id}}: fetch one appliance.</li>
 *   <li>{@code GET /api/appliances/{id}/telemetry}: list a registered appliance's
 *   telemetry history.</li>
 *   <li>{@code POST /api/appliances/{id}/telemetry}: ingest one telemetry reading.</li>
 *   <li>{@code GET /api/appliances/{id}/tracking}: get active and completed tracking
 *   sessions.</li>
 *   <li>{@code POST /api/appliances/{id}/tracking}: start usage tracking.</li>
 *   <li>{@code POST /api/appliances/{id}/tracking/stop}: stop active usage tracking.</li>
 *   <li>{@code GET /api/appliances/{id}/tasks}: list automatic tasks.</li>
 *   <li>{@code POST /api/appliances/{id}/tasks}: create an automatic task.</li>
 *   <li>{@code PATCH /api/appliances/{id}/tasks/{taskId}}: report a controller status
 *   transition.</li>
 *   <li>{@code POST /api/appliances/{id}/tasks/{taskId}/cancel}: cancel a task.</li>
 * </ul>
 *
 * <p>Invalid input is translated into a {@code 400} response, unknown appliances, tasks or
 * routes into {@code 404}, duplicate registrations and state conflicts into {@code 409},
 * unsupported methods into {@code 405}, and unexpected failures into {@code 500}. The
 * exchange is always closed after handling.</p>
 */
public final class ApplianceHttpHandler implements HttpHandler {

    private static final Logger LOGGER = System.getLogger(ApplianceHttpHandler.class.getName());
    private static final String BASE_PATH = "/api/appliances";

    private final ApplianceService service;
    private final TaskService taskService;
    private final UsageTrackingService trackingService;
    private final ObjectMapper mapper;

    /**
     * Creates a handler backed by the supplied services and JSON mapper.
     *
     * @param service         the appliance service used to process appliance and telemetry
     *                        requests; must not be {@code null}
     * @param taskService     the service used to manage automatic tasks; must not be
     *                        {@code null}
     * @param trackingService the service used to manage usage tracking; must not be
     *                        {@code null}
     * @param mapper          the mapper used to deserialize requests and serialize
     *                        responses; must not be {@code null}
     * @throws IllegalArgumentException if any dependency is {@code null}
     */
    public ApplianceHttpHandler(
            ApplianceService service,
            TaskService taskService,
            UsageTrackingService trackingService,
            ObjectMapper mapper) {
        if (service == null) {
            throw new IllegalArgumentException("service is required");
        }
        if (taskService == null) {
            throw new IllegalArgumentException("taskService is required");
        }
        if (trackingService == null) {
            throw new IllegalArgumentException("trackingService is required");
        }
        if (mapper == null) {
            throw new IllegalArgumentException("mapper is required");
        }
        this.service = service;
        this.taskService = taskService;
        this.trackingService = trackingService;
        this.mapper = mapper;
    }

    /**
     * Routes and handles one HTTP exchange, mapping exceptions to JSON error responses
     * and closing the exchange when finished.
     *
     * @param exchange the HTTP exchange to handle
     * @throws IOException if writing the response fails
     */
    @Override
    public void handle(HttpExchange exchange) throws IOException {
        try {
            route(exchange);
        } catch (IllegalArgumentException exception) {
            sendError(exchange, 400, exception.getMessage());
        } catch (JsonProcessingException exception) {
            sendError(exchange, 400, "Invalid JSON request body");
        } catch (ApplianceNotFoundException | TaskNotFoundException exception) {
            sendError(exchange, 404, exception.getMessage());
        } catch (ApplianceAlreadyExistsException
                 | TrackingConflictException
                 | InvalidTaskTransitionException exception) {
            sendError(exchange, 409, exception.getMessage());
        } catch (UnsupportedCapabilityException exception) {
            sendError(exchange, 400, exception.getMessage());
        } catch (RuntimeException exception) {
            LOGGER.log(Level.ERROR, "Unexpected error while handling an HTTP request", exception);
            sendError(exchange, 500, "Internal server error");
        } finally {
            exchange.close();
        }
    }

    /**
     * Dispatches a request to the collection, appliance or telemetry handler based on its
     * path.
     */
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
        } else if (segments.size() == 2) {
            handleApplianceSubresource(exchange, segments.getFirst(), segments.get(1));
        } else if (segments.size() == 3 && "tracking".equals(segments.get(1))
                && "stop".equals(segments.get(2))) {
            handleTrackingStop(exchange, segments.getFirst());
        } else if (segments.size() == 3 && "tasks".equals(segments.get(1))) {
            handleTask(exchange, segments.getFirst(), segments.get(2));
        } else if (segments.size() == 4 && "tasks".equals(segments.get(1))
                && "cancel".equals(segments.get(3))) {
            handleTaskCancel(exchange, segments.getFirst(), segments.get(2));
        } else {
            sendError(exchange, 404, "Endpoint not found");
        }
    }

    /**
     * Dispatches a two-segment appliance subresource route.
     */
    private void handleApplianceSubresource(
            HttpExchange exchange, String applianceId, String subresource) throws IOException {
        switch (subresource) {
            case "telemetry" -> handleTelemetry(exchange, applianceId);
            case "tracking" -> handleTracking(exchange, applianceId);
            case "tasks" -> handleTasks(exchange, applianceId);
            default -> sendError(exchange, 404, "Endpoint not found");
        }
    }

    /**
     * Extracts the non-empty path segments following the API base path.
     */
    private List<String> pathSegments(String path) {
        String remainder = path.substring(BASE_PATH.length());
        return Arrays.stream(remainder.split("/"))
                .filter(segment -> !segment.isEmpty())
                .toList();
    }

    /**
     * Handles {@code GET} and {@code POST} requests on the appliance collection.
     */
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

    /**
     * Handles {@code GET} requests for one appliance.
     */
    private void handleAppliance(HttpExchange exchange, String applianceId) throws IOException {
        if (!"GET".equals(exchange.getRequestMethod())) {
            sendError(exchange, 405, "Method not allowed", "GET");
            return;
        }
        ApplianceSnapshot snapshot = service.getAppliance(applianceId)
                .orElseThrow(() -> new ApplianceNotFoundException(applianceId));
        sendJson(exchange, 200, toResponse(snapshot));
    }

    /**
     * Handles {@code GET} requests for telemetry history and {@code POST} requests that
     * ingest telemetry for one appliance.
     */
    private void handleTelemetry(HttpExchange exchange, String applianceId) throws IOException {
        String method = exchange.getRequestMethod();
        if ("GET".equals(method)) {
            List<ReadingResponse> readings = service.listTelemetry(applianceId).stream()
                    .map(this::toReadingResponse)
                    .toList();
            sendJson(exchange, 200, readings);
        } else if ("POST".equals(method)) {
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
        } else {
            sendError(exchange, 405, "Method not allowed", "GET, POST");
        }
    }

    /**
     * Handles {@code GET} tracking queries and {@code POST} tracking start requests.
     */
    private void handleTracking(HttpExchange exchange, String applianceId) throws IOException {
        String method = exchange.getRequestMethod();
        if ("GET".equals(method)) {
            UsageTrackingState state = trackingService.getTracking(applianceId);
            sendJson(exchange, 200, toTrackingResponse(state));
        } else if ("POST".equals(method)) {
            UsageSessionSummary session = trackingService.startTracking(applianceId);
            sendJson(exchange, 201, toUsageSessionResponse(session));
        } else {
            sendError(exchange, 405, "Method not allowed", "GET, POST");
        }
    }

    /**
     * Handles {@code POST} requests that stop active usage tracking.
     */
    private void handleTrackingStop(HttpExchange exchange, String applianceId) throws IOException {
        if (!"POST".equals(exchange.getRequestMethod())) {
            sendError(exchange, 405, "Method not allowed", "POST");
            return;
        }
        UsageSessionSummary session = trackingService.stopTracking(applianceId);
        sendJson(exchange, 200, toUsageSessionResponse(session));
    }

    /**
     * Handles {@code GET} task listings and {@code POST} task creation requests.
     */
    private void handleTasks(HttpExchange exchange, String applianceId) throws IOException {
        String method = exchange.getRequestMethod();
        if ("GET".equals(method)) {
            List<TaskResponse> tasks = taskService.listTasks(applianceId).stream()
                    .map(this::toTaskResponse)
                    .toList();
            sendJson(exchange, 200, tasks);
        } else if ("POST".equals(method)) {
            CreateTaskRequest request = readBody(exchange, CreateTaskRequest.class);
            TaskType type = TaskType.parse(request.type());
            TaskParameters parameters = new TaskParameters(
                    request.durationMinutes(),
                    request.level(),
                    request.targetTemperature(),
                    request.program(),
                    request.delayMinutes());
            ScheduledTask task = taskService.createTask(applianceId, type, parameters);
            sendJson(exchange, 201, toTaskResponse(task));
        } else {
            sendError(exchange, 405, "Method not allowed", "GET, POST");
        }
    }

    /**
     * Handles {@code PATCH} controller status updates for one task.
     */
    private void handleTask(
            HttpExchange exchange, String applianceId, String taskId) throws IOException {
        if (!"PATCH".equals(exchange.getRequestMethod())) {
            sendError(exchange, 405, "Method not allowed", "PATCH");
            return;
        }
        TaskStatusRequest request = readBody(exchange, TaskStatusRequest.class);
        TaskStatus target = TaskStatus.parse(request.status());
        ScheduledTask task = taskService.transitionTask(
                applianceId, taskId, target, request.errorMessage());
        sendJson(exchange, 200, toTaskResponse(task));
    }

    /**
     * Handles {@code POST} requests that cancel a task.
     */
    private void handleTaskCancel(
            HttpExchange exchange, String applianceId, String taskId) throws IOException {
        if (!"POST".equals(exchange.getRequestMethod())) {
            sendError(exchange, 405, "Method not allowed", "POST");
            return;
        }
        ScheduledTask task = taskService.cancelTask(applianceId, taskId);
        sendJson(exchange, 200, toTaskResponse(task));
    }

    /**
     * Handles {@code POST} requests that register a new appliance.
     */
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
        if (request.capabilities() != null) {
            for (String capability : request.capabilities()) {
                builder.addCapability(ApplianceCapability.parse(capability));
            }
        }
        Appliance appliance = builder.build();
        service.registerAppliance(appliance);
        sendJson(exchange, 201, toResponse(new ApplianceSnapshot(appliance, null)));
    }

    /**
     * Deserializes a non-empty JSON request body.
     */
    private <T> T readBody(HttpExchange exchange, Class<T> bodyType) throws IOException {
        T body = mapper.readValue(exchange.getRequestBody(), bodyType);
        if (body == null) {
            throw new IllegalArgumentException("Request body is required");
        }
        return body;
    }

    /**
     * Parses a required ISO-8601 instant timestamp.
     */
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

    /**
     * Parses an optional operating state name case-insensitively.
     *
     * @return the matching state, or {@code null} when the input is {@code null}
     */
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

    /**
     * Converts an appliance snapshot to its HTTP response representation.
     */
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
                appliance.capabilities().stream().map(Enum::name).toList(),
                latestReading);
    }

    /**
     * Converts a scheduled task view to its HTTP response representation.
     */
    private TaskResponse toTaskResponse(ScheduledTask scheduledTask) {
        ApplianceTask task = scheduledTask.task();
        TaskParameters parameters = task.parameters();
        return new TaskResponse(
                task.id(),
                task.applianceId(),
                task.type().name(),
                new TaskParametersResponse(
                        parameters.durationMinutes(),
                        parameters.level(),
                        parameters.targetTemperature(),
                        parameters.program(),
                        parameters.delayMinutes()),
                task.status().name(),
                task.createdAt().toString(),
                task.startedAt() == null ? null : task.startedAt().toString(),
                task.completedAt() == null ? null : task.completedAt().toString(),
                task.errorMessage(),
                scheduledTask.queuePosition(),
                scheduledTask.scheduledStartAt() == null
                        ? null
                        : scheduledTask.scheduledStartAt().toString(),
                scheduledTask.scheduledEndAt() == null
                        ? null
                        : scheduledTask.scheduledEndAt().toString());
    }

    /**
     * Converts a tracking state snapshot to its HTTP response representation.
     */
    private TrackingResponse toTrackingResponse(UsageTrackingState state) {
        return new TrackingResponse(
                state.active() == null ? null : toUsageSessionResponse(state.active()),
                state.completed().stream().map(this::toUsageSessionResponse).toList());
    }

    /**
     * Converts a usage-session summary to its HTTP response representation.
     */
    private UsageSessionResponse toUsageSessionResponse(UsageSessionSummary summary) {
        return new UsageSessionResponse(
                summary.id(),
                summary.applianceId(),
                summary.startedAt().toString(),
                summary.endedAt() == null ? null : summary.endedAt().toString(),
                summary.active(),
                summary.durationSeconds(),
                summary.readingCount(),
                summary.currentTemperature(),
                summary.minimumTemperature(),
                summary.maximumTemperature(),
                summary.averageTemperature());
    }

    /**
     * Converts a domain reading to its HTTP response representation.
     */
    private ReadingResponse toReadingResponse(SensorReading reading) {
        return new ReadingResponse(
                reading.applianceId(),
                reading.timestamp().toString(),
                reading.temperature(),
                reading.powerUsage(),
                reading.operatingState() == null ? null : reading.operatingState().name());
    }

    /**
     * Sends a JSON error response without an {@code Allow} header.
     */
    private void sendError(HttpExchange exchange, int status, String message) throws IOException {
        sendError(exchange, status, message, null);
    }

    /**
     * Sends a JSON error response, optionally setting the {@code Allow} header for
     * {@code 405} responses. Blank messages are replaced with a generic error.
     */
    private void sendError(HttpExchange exchange, int status, String message, String allowedMethods)
            throws IOException {
        if (allowedMethods != null) {
            exchange.getResponseHeaders().set("Allow", allowedMethods);
        }
        String safeMessage = message == null || message.isBlank() ? "Request failed" : message;
        sendJson(exchange, status, new ErrorResponse(safeMessage));
    }

    /**
     * Serializes a response body as UTF-8 JSON, sets the response status and content type,
     * and writes the body.
     */
    private void sendJson(HttpExchange exchange, int status, Object body) throws IOException {
        byte[] payload = mapper.writeValueAsBytes(body);
        exchange.getResponseHeaders().set("Content-Type", "application/json; charset=utf-8");
        exchange.sendResponseHeaders(status, payload.length);
        try (OutputStream output = exchange.getResponseBody()) {
            output.write(payload);
        }
    }
}
