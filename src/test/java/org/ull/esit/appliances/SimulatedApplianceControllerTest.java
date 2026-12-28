package org.ull.esit.appliances;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import org.ull.esit.server.CentralServer;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.file.Path;
import java.time.Instant;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Verifies that simulated appliance controllers claim, execute and report server tasks.
 */
class SimulatedApplianceControllerTest {

    private static final ObjectMapper MAPPER = new ObjectMapper();

    @Test
    void claimsScheduledTaskAndReportsCompletion() throws Exception {
        try (CentralServer server = new CentralServer(0, Path.of(":memory:"))) {
            server.start();
            String baseUrl = "http://localhost:" + server.getPort();
            SimulatorClient client = new SimulatorClient(baseUrl, MAPPER);
            SimulatedAppliance stove = SimulatedAppliance.stove();
            assertTrue(client.register(stove));
            SimulatedApplianceController controller =
                    new SimulatedApplianceController(stove, client);

            String taskId = createTask(baseUrl,
                    """
                    {"type": "START_AT_LEVEL", "level": 4, "durationMinutes": 1}
                    """);

            Instant startedAt = Instant.parse("2026-01-01T10:00:00Z");
            SimulatedReading first = controller.tick(startedAt);
            assertEquals("stove-1", first.applianceId());
            assertTrue(stove.hasActiveTask());
            assertEquals("RUNNING", taskStatus(baseUrl, taskId));

            SimulatedReading later = controller.tick(startedAt.plusSeconds(30));
            assertTrue(later.temperature() > first.temperature());
            assertEquals("RUNNING", taskStatus(baseUrl, taskId));

            controller.tick(startedAt.plusSeconds(61));
            assertEquals("COMPLETED", taskStatus(baseUrl, taskId));
            assertFalse(stove.hasActiveTask());
        }
    }

    @Test
    void clearsActiveTaskWhenCancelledByDashboard() throws Exception {
        try (CentralServer server = new CentralServer(0, Path.of(":memory:"))) {
            server.start();
            String baseUrl = "http://localhost:" + server.getPort();
            SimulatorClient client = new SimulatorClient(baseUrl, MAPPER);
            SimulatedAppliance stove = SimulatedAppliance.stove();
            assertTrue(client.register(stove));
            SimulatedApplianceController controller =
                    new SimulatedApplianceController(stove, client);

            String taskId = createTask(baseUrl,
                    """
                    {"type": "PREHEAT", "targetTemperature": 220}
                    """);
            Instant startedAt = Instant.parse("2026-01-01T10:00:00Z");
            controller.tick(startedAt);
            assertTrue(stove.hasActiveTask());

            HttpResponse<String> cancelResponse = HttpClient.newHttpClient().send(
                    HttpRequest.newBuilder(URI.create(
                            baseUrl + "/api/appliances/stove-1/tasks/" + taskId + "/cancel"))
                            .POST(HttpRequest.BodyPublishers.noBody())
                            .build(),
                    HttpResponse.BodyHandlers.ofString());
            assertEquals(200, cancelResponse.statusCode());
            assertEquals("CANCELLED", MAPPER.readTree(cancelResponse.body())
                    .get("status").asText());

            controller.tick(startedAt.plusSeconds(2));
            assertFalse(stove.hasActiveTask());
            assertEquals("CANCELLED", taskStatus(baseUrl, taskId));
        }
    }

    private static String createTask(String baseUrl, String body) throws Exception {
        HttpResponse<String> response = HttpClient.newHttpClient().send(
                HttpRequest.newBuilder(URI.create(baseUrl + "/api/appliances/stove-1/tasks"))
                        .header("Content-Type", "application/json")
                        .POST(HttpRequest.BodyPublishers.ofString(body))
                        .build(),
                HttpResponse.BodyHandlers.ofString());
        assertEquals(201, response.statusCode());
        JsonNode json = MAPPER.readTree(response.body());
        return json.get("id").asText();
    }

    private static String taskStatus(String baseUrl, String taskId) throws Exception {
        HttpResponse<String> response = HttpClient.newHttpClient().send(
                HttpRequest.newBuilder(URI.create(baseUrl + "/api/appliances/stove-1/tasks"))
                        .GET()
                        .build(),
                HttpResponse.BodyHandlers.ofString());
        assertEquals(200, response.statusCode());
        for (JsonNode task : MAPPER.readTree(response.body())) {
            if (task.get("id").asText().equals(taskId)) {
                return task.get("status").asText();
            }
        }
        throw new AssertionError("Task not found: " + taskId);
    }
}
