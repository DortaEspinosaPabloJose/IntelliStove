package org.ull.esit.appliances;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.ull.esit.model.TaskParameters;
import org.ull.esit.model.TaskStatus;
import org.ull.esit.model.TaskType;

import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Small HTTP client used by the simulator to register appliances and publish telemetry
 * through the central server's public API.
 */
final class SimulatorClient {

    private static final Duration REQUEST_TIMEOUT = Duration.ofSeconds(5);

    private final String baseUrl;
    private final HttpClient httpClient;
    private final ObjectMapper mapper;

    /**
     * Creates a client targeting the central server at {@code baseUrl}.
     *
     * @param baseUrl server base URL, without the API path
     * @param mapper  mapper used to serialize JSON request bodies
     * @throws IllegalArgumentException if {@code baseUrl} or {@code mapper} is missing
     */
    SimulatorClient(String baseUrl, ObjectMapper mapper) {
        if (baseUrl == null || baseUrl.isBlank()) {
            throw new IllegalArgumentException("baseUrl is required");
        }
        if (mapper == null) {
            throw new IllegalArgumentException("mapper is required");
        }
        this.baseUrl = stripTrailingSlashes(baseUrl.trim());
        this.httpClient = HttpClient.newHttpClient();
        this.mapper = mapper;
    }

    /**
     * Registers a simulated appliance.
     *
     * @param appliance the appliance definition to register
     * @return {@code true} if it was newly registered, {@code false} if the server already
     *         had an appliance with the same identifier
     * @throws IOException          if the request fails or returns an unexpected status
     * @throws InterruptedException if the HTTP request is interrupted
     */
    boolean register(SimulatedAppliance appliance) throws IOException, InterruptedException {
        String body = mapper.writeValueAsString(Map.of(
                "id", appliance.id(),
                "name", appliance.name(),
                "type", appliance.type(),
                "manufacturer", appliance.manufacturer(),
                "model", appliance.model(),
                "networkAddress", appliance.networkAddress(),
                "sensors", appliance.sensors(),
                "capabilities", appliance.capabilities().stream().map(Enum::name).toList()));
        HttpRequest request = HttpRequest.newBuilder(URI.create(baseUrl + "/api/appliances"))
                .timeout(REQUEST_TIMEOUT)
                .header("Content-Type", "application/json")
                .POST(HttpRequest.BodyPublishers.ofString(body))
                .build();
        HttpResponse<String> response = httpClient.send(request, HttpResponse.BodyHandlers.ofString());
        if (response.statusCode() == 201) {
            return true;
        }
        if (response.statusCode() == 409) {
            return false;
        }
        throw new IOException("Failed to register appliance " + appliance.id()
                + ": HTTP " + response.statusCode() + " " + response.body());
    }

    /**
     * Publishes one telemetry reading for a registered appliance.
     *
     * @param reading the reading to publish
     * @throws IOException          if the request fails or is rejected by the server
     * @throws InterruptedException if the HTTP request is interrupted
     */
    void sendReading(SimulatedReading reading) throws IOException, InterruptedException {
        String body = mapper.writeValueAsString(Map.of(
                "timestamp", reading.timestamp().toString(),
                "temperature", reading.temperature(),
                "powerUsage", reading.powerUsage(),
                "operatingState", reading.operatingState().name()));
        URI uri = URI.create(baseUrl + "/api/appliances/" + reading.applianceId() + "/telemetry");
        HttpRequest request = HttpRequest.newBuilder(uri)
                .timeout(REQUEST_TIMEOUT)
                .header("Content-Type", "application/json")
                .POST(HttpRequest.BodyPublishers.ofString(body))
                .build();
        HttpResponse<String> response = httpClient.send(request, HttpResponse.BodyHandlers.ofString());
        if (response.statusCode() != 201) {
            throw new IOException("Failed to send telemetry for " + reading.applianceId()
                    + ": HTTP " + response.statusCode() + " " + response.body());
        }
    }

    /**
     * Fetches all tasks known to the server for one simulated appliance.
     *
     * @param applianceId the appliance identifier
     * @return the tasks ordered as returned by the server
     * @throws IOException          if the request fails or the response cannot be parsed
     * @throws InterruptedException if the HTTP request is interrupted
     */
    List<SimulatedTask> fetchTasks(String applianceId) throws IOException, InterruptedException {
        URI uri = URI.create(baseUrl + "/api/appliances/" + applianceId + "/tasks");
        HttpRequest request = HttpRequest.newBuilder(uri)
                .timeout(REQUEST_TIMEOUT)
                .GET()
                .build();
        HttpResponse<String> response = httpClient.send(request, HttpResponse.BodyHandlers.ofString());
        if (response.statusCode() != 200) {
            throw new IOException("Failed to list tasks for " + applianceId
                    + ": HTTP " + response.statusCode() + " " + response.body());
        }
        JsonNode root = mapper.readTree(response.body());
        if (!root.isArray()) {
            throw new IOException("Task list response for " + applianceId + " was not an array");
        }
        List<SimulatedTask> tasks = new ArrayList<>();
        for (JsonNode node : root) {
            JsonNode parametersNode = node.get("parameters");
            TaskParameters parameters = parametersNode == null || parametersNode.isNull()
                    ? new TaskParameters(null, null, null, null, null)
                    : new TaskParameters(
                            nullableInt(parametersNode, "durationMinutes"),
                            nullableInt(parametersNode, "level"),
                            nullableDouble(parametersNode, "targetTemperature"),
                            nullableText(parametersNode, "program"),
                            nullableInt(parametersNode, "delayMinutes"));
            String startedAtText = nullableText(node, "startedAt");
            tasks.add(new SimulatedTask(
                    node.get("id").asText(),
                    TaskType.parse(node.get("type").asText()),
                    parameters,
                    TaskStatus.parse(node.get("status").asText()),
                    startedAtText == null ? null : Instant.parse(startedAtText)));
        }
        return tasks;
    }

    /**
     * Reports a controller-driven status transition for one task.
     *
     * @param applianceId  the appliance identifier owning the task
     * @param taskId       the task identifier
     * @param status       the target status
     * @param errorMessage optional failure reason when transitioning to {@code FAILED}
     * @throws IOException          if the request fails or is rejected by the server
     * @throws InterruptedException if the HTTP request is interrupted
     */
    void updateTaskStatus(
            String applianceId, String taskId, TaskStatus status, String errorMessage)
            throws IOException, InterruptedException {
        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("status", status.name());
        if (errorMessage != null) {
            payload.put("errorMessage", errorMessage);
        }
        URI uri = URI.create(
                baseUrl + "/api/appliances/" + applianceId + "/tasks/" + taskId);
        HttpRequest request = HttpRequest.newBuilder(uri)
                .timeout(REQUEST_TIMEOUT)
                .header("Content-Type", "application/json")
                .method("PATCH", HttpRequest.BodyPublishers.ofString(
                        mapper.writeValueAsString(payload)))
                .build();
        HttpResponse<String> response = httpClient.send(request, HttpResponse.BodyHandlers.ofString());
        if (response.statusCode() != 200) {
            throw new IOException("Failed to update task " + taskId + " for " + applianceId
                    + ": HTTP " + response.statusCode() + " " + response.body());
        }
    }

    private static Integer nullableInt(JsonNode node, String field) {
        JsonNode value = node.get(field);
        return value == null || value.isNull() ? null : value.asInt();
    }

    private static Double nullableDouble(JsonNode node, String field) {
        JsonNode value = node.get(field);
        return value == null || value.isNull() ? null : value.asDouble();
    }

    private static String nullableText(JsonNode node, String field) {
        JsonNode value = node.get(field);
        return value == null || value.isNull() ? null : value.asText();
    }

    private static String stripTrailingSlashes(String value) {
        String result = value;
        while (result.endsWith("/")) {
            result = result.substring(0, result.length() - 1);
        }
        return result;
    }
}
