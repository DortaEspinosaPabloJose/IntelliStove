package org.ull.esit.server;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.ull.esit.support.MutableClock;

import java.io.IOException;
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
 * Exercises the central server's HTTP/JSON API end to end against an ephemeral port and
 * an isolated SQLite database.
 */
class CentralServerTest {

    private static final ObjectMapper MAPPER = new ObjectMapper();

    @TempDir
    Path tempDir;

    private Path databasePath;
    private CentralServer server;
    private HttpClient client;
    private String serverUrl;
    private String baseUrl;

    @BeforeEach
    void setUp() throws IOException {
        databasePath = tempDir.resolve("intellistove.db");
        startServer(databasePath);
    }

    @AfterEach
    void tearDown() {
        server.stop();
    }

    @Test
    void servesDashboardAndStaticAssets() throws Exception {
        HttpResponse<String> index = sendTo(serverUrl + "/", "GET", null);
        assertEquals(200, index.statusCode());
        assertTrue(contentType(index).startsWith("text/html"));
        assertTrue(index.body().contains("IntelliStove"));
        assertTrue(index.body().contains("task-modal"));
        assertTrue(index.body().contains("flush-modal"));
        assertTrue(index.body().contains("flush-full-reset"));
        assertTrue(index.body().contains("flush-full-reset-warning"));

        HttpResponse<String> script = sendTo(serverUrl + "/app.js", "GET", null);
        assertEquals(200, script.statusCode());
        assertTrue(contentType(script).startsWith("application/javascript"));
        assertTrue(script.body().contains("/api/appliances"));
        assertTrue(script.body().contains("/tasks"));
        assertTrue(script.body().contains("/tracking"));
        assertTrue(script.body().contains("/api/admin/flush"));
        assertTrue(script.body().contains("SCHEDULED"));
        assertTrue(script.body().contains("queuePosition"));
        assertTrue(script.body().contains("scheduledStartAt"));
        assertFalse(script.body().contains("PENDING"));

        HttpResponse<String> styles = sendTo(serverUrl + "/styles.css", "GET", null);
        assertEquals(200, styles.statusCode());
        assertTrue(styles.body().contains(".status-scheduled"));

        HttpResponse<String> missing = sendTo(serverUrl + "/missing", "GET", null);
        assertEquals(404, missing.statusCode());

        HttpResponse<String> postDashboard = sendTo(serverUrl + "/", "POST", null);
        assertEquals(405, postDashboard.statusCode());
        assertEquals("GET", postDashboard.headers().firstValue("Allow").orElse(""));
    }

    @Test
    void registersListsAndGetsAppliance() throws Exception {
        HttpResponse<String> created = post("/", """
                {
                  "id": "fridge-1",
                  "name": "Kitchen fridge",
                  "type": "refrigerator",
                  "manufacturer": "Acme",
                  "model": "Cool-100",
                  "networkAddress": "192.168.1.10",
                  "sensors": ["temperature", "power"]
                }
                """);

        assertEquals(201, created.statusCode());
        assertTrue(contentType(created).startsWith("application/json"));
        JsonNode createdBody = MAPPER.readTree(created.body());
        assertEquals("fridge-1", createdBody.get("id").asText());
        assertEquals(2, createdBody.get("sensors").size());
        assertFalse(createdBody.has("latestReading"));

        HttpResponse<String> list = get("/");
        assertEquals(200, list.statusCode());
        JsonNode listBody = MAPPER.readTree(list.body());
        assertTrue(listBody.isArray());
        assertEquals(1, listBody.size());
        assertEquals("fridge-1", listBody.get(0).get("id").asText());

        HttpResponse<String> fetched = get("/fridge-1");
        assertEquals(200, fetched.statusCode());
        assertEquals("Kitchen fridge", MAPPER.readTree(fetched.body()).get("name").asText());
    }

    @Test
    void ingestsTelemetryAndReturnsLatestReading() throws Exception {
        post("/", """
                {"id": "fridge-1", "name": "Kitchen fridge", "type": "refrigerator"}
                """);

        HttpResponse<String> telemetry = post("/fridge-1/telemetry", """
                {
                  "timestamp": "2026-01-01T10:15:30Z",
                  "temperature": 4.5,
                  "powerUsage": 120.0,
                  "operatingState": "on"
                }
                """);

        assertEquals(201, telemetry.statusCode());
        JsonNode telemetryBody = MAPPER.readTree(telemetry.body());
        assertEquals("fridge-1", telemetryBody.get("applianceId").asText());
        assertEquals("2026-01-01T10:15:30Z", telemetryBody.get("timestamp").asText());
        assertEquals(4.5, telemetryBody.get("temperature").asDouble());
        assertEquals("ON", telemetryBody.get("operatingState").asText());

        HttpResponse<String> fetched = get("/fridge-1");
        assertEquals(200, fetched.statusCode());
        JsonNode latestReading = MAPPER.readTree(fetched.body()).get("latestReading");
        assertEquals(4.5, latestReading.get("temperature").asDouble());
        assertEquals(120.0, latestReading.get("powerUsage").asDouble());
        assertEquals("ON", latestReading.get("operatingState").asText());
    }

    @Test
    void returnsTelemetryHistoryInChronologicalOrder() throws Exception {
        post("/", """
                {"id": "fridge-1", "name": "Kitchen fridge", "type": "refrigerator"}
                """);

        HttpResponse<String> empty = get("/fridge-1/telemetry");
        assertEquals(200, empty.statusCode());
        assertEquals(0, MAPPER.readTree(empty.body()).size());

        post("/fridge-1/telemetry", """
                {"timestamp": "2026-01-01T10:15:30Z", "temperature": 4.5}
                """);
        post("/fridge-1/telemetry", """
                {"timestamp": "2026-01-01T10:20:30Z", "temperature": 4.0, "operatingState": "STANDBY"}
                """);

        HttpResponse<String> history = get("/fridge-1/telemetry");
        assertEquals(200, history.statusCode());
        JsonNode readings = MAPPER.readTree(history.body());
        assertTrue(readings.isArray());
        assertEquals(2, readings.size());
        assertEquals("2026-01-01T10:15:30Z", readings.get(0).get("timestamp").asText());
        assertEquals(4.5, readings.get(0).get("temperature").asDouble());
        assertEquals("2026-01-01T10:20:30Z", readings.get(1).get("timestamp").asText());
        assertEquals("STANDBY", readings.get(1).get("operatingState").asText());

        assertEquals(404, get("/missing/telemetry").statusCode());
    }

    @Test
    void registersCapabilitiesAndRejectsUnknownCapabilities() throws Exception {
        HttpResponse<String> created = post("/", """
                {
                  "id": "stove-1",
                  "name": "Kitchen stove",
                  "type": "stove",
                  "capabilities": ["USAGE_TRACKING", "START_AT_LEVEL", "KEEP_WARM"]
                }
                """);
        assertEquals(201, created.statusCode());
        JsonNode createdBody = MAPPER.readTree(created.body());
        assertEquals(3, createdBody.get("capabilities").size());
        assertEquals("USAGE_TRACKING", createdBody.get("capabilities").get(0).asText());

        HttpResponse<String> fetched = get("/stove-1");
        assertEquals(200, fetched.statusCode());
        assertEquals(3, MAPPER.readTree(fetched.body()).get("capabilities").size());

        HttpResponse<String> invalid = post("/", """
                {"id": "bad-1", "name": "Bad", "type": "other", "capabilities": ["FLY"]}
                """);
        assertEquals(400, invalid.statusCode());
    }

    @Test
    void managesUsageTrackingSessions() throws Exception {
        post("/", """
                {
                  "id": "fridge-1",
                  "name": "Kitchen fridge",
                  "type": "refrigerator",
                  "capabilities": ["USAGE_TRACKING"]
                }
                """);

        HttpResponse<String> started = post("/fridge-1/tracking", null);
        assertEquals(201, started.statusCode());
        JsonNode startedBody = MAPPER.readTree(started.body());
        assertTrue(startedBody.get("active").asBoolean());
        assertEquals("fridge-1", startedBody.get("applianceId").asText());
        assertEquals(0, startedBody.get("durationSeconds").asLong());

        HttpResponse<String> duplicate = post("/fridge-1/tracking", null);
        assertEquals(409, duplicate.statusCode());

        post("/fridge-1/telemetry", """
                {"timestamp": "%s", "temperature": 4.5}
                """.formatted(java.time.Instant.now().toString()));
        post("/fridge-1/telemetry", """
                {"timestamp": "%s", "temperature": 5.5}
                """.formatted(java.time.Instant.now().plusSeconds(1).toString()));

        HttpResponse<String> active = get("/fridge-1/tracking");
        assertEquals(200, active.statusCode());
        JsonNode activeBody = MAPPER.readTree(active.body());
        assertEquals(2, activeBody.get("active").get("readingCount").asInt());
        assertEquals(5.5, activeBody.get("active").get("currentTemperature").asDouble());
        assertEquals(4.5, activeBody.get("active").get("minimumTemperature").asDouble());
        assertEquals(5.5, activeBody.get("active").get("maximumTemperature").asDouble());
        assertEquals(5.0, activeBody.get("active").get("averageTemperature").asDouble());

        HttpResponse<String> stopped = post("/fridge-1/tracking/stop", null);
        assertEquals(200, stopped.statusCode());
        JsonNode stoppedBody = MAPPER.readTree(stopped.body());
        assertFalse(stoppedBody.get("active").asBoolean());
        assertTrue(stoppedBody.has("endedAt"));

        HttpResponse<String> history = get("/fridge-1/tracking");
        assertEquals(200, history.statusCode());
        JsonNode historyBody = MAPPER.readTree(history.body());
        assertFalse(historyBody.has("active"));
        assertEquals(1, historyBody.get("completed").size());

        post("/", """
                {"id": "plain-1", "name": "Plain", "type": "other"}
                """);
        assertEquals(400, post("/plain-1/tracking", null).statusCode());
        assertEquals(404, get("/missing/tracking").statusCode());
    }

    @Test
    void managesAutomaticTaskLifecycle() throws Exception {
        post("/", """
                {
                  "id": "stove-1",
                  "name": "Kitchen stove",
                  "type": "stove",
                  "capabilities": ["START_AT_LEVEL", "PREHEAT"]
                }
                """);

        HttpResponse<String> created = post("/stove-1/tasks", """
                {"type": "START_AT_LEVEL", "level": 4, "durationMinutes": 30}
                """);
        assertEquals(201, created.statusCode());
        JsonNode createdBody = MAPPER.readTree(created.body());
        String taskId = createdBody.get("id").asText();
        assertEquals("SCHEDULED", createdBody.get("status").asText());
        assertEquals(4, createdBody.get("parameters").get("level").asInt());
        assertEquals(1, createdBody.get("queuePosition").asInt());
        assertTrue(createdBody.has("scheduledStartAt"));
        assertTrue(createdBody.has("scheduledEndAt"));
        assertFalse(createdBody.has("startedAt"));
        assertFalse(createdBody.has("completedAt"));

        assertEquals(400, post("/stove-1/tasks", """
                {"type": "START_AT_LEVEL", "level": 9, "durationMinutes": 30}
                """).statusCode());
        assertEquals(400, post("/stove-1/tasks", """
                {"type": "PREHEAT", "targetTemperature": 180, "durationMinutes": 10}
                """).statusCode());
        assertEquals(400, post("/stove-1/tasks", """
                {"type": "BAKE_AT_TEMPERATURE", "targetTemperature": 180, "durationMinutes": 10}
                """).statusCode());
        assertEquals(404, post("/missing/tasks", """
                {"type": "PREHEAT", "targetTemperature": 180}
                """).statusCode());

        HttpResponse<String> running = send(
                "PATCH", "/stove-1/tasks/" + taskId, """
                        {"status": "RUNNING"}
                        """);
        assertEquals(200, running.statusCode());
        JsonNode runningBody = MAPPER.readTree(running.body());
        assertEquals("RUNNING", runningBody.get("status").asText());
        assertTrue(runningBody.has("startedAt"));

        HttpResponse<String> completed = send(
                "PATCH", "/stove-1/tasks/" + taskId, """
                        {"status": "COMPLETED"}
                        """);
        assertEquals(200, completed.statusCode());
        assertTrue(MAPPER.readTree(completed.body()).has("completedAt"));

        assertEquals(409, send("PATCH", "/stove-1/tasks/" + taskId, """
                {"status": "COMPLETED"}
                """).statusCode());

        HttpResponse<String> second = post("/stove-1/tasks", """
                {"type": "PREHEAT", "targetTemperature": 180}
                """);
        String secondId = MAPPER.readTree(second.body()).get("id").asText();
        HttpResponse<String> cancelled = post("/stove-1/tasks/" + secondId + "/cancel", null);
        assertEquals(200, cancelled.statusCode());
        assertEquals("CANCELLED", MAPPER.readTree(cancelled.body()).get("status").asText());

        HttpResponse<String> failedTask = post("/stove-1/tasks", """
                {"type": "PREHEAT", "targetTemperature": 180}
                """);
        String failedId = MAPPER.readTree(failedTask.body()).get("id").asText();
        send("PATCH", "/stove-1/tasks/" + failedId, """
                {"status": "RUNNING"}
                """);
        HttpResponse<String> failed = send(
                "PATCH", "/stove-1/tasks/" + failedId, """
                        {"status": "FAILED", "errorMessage": "Sensor unavailable"}
                        """);
        assertEquals(200, failed.statusCode());
        assertEquals("Sensor unavailable",
                MAPPER.readTree(failed.body()).get("errorMessage").asText());

        HttpResponse<String> tasks = get("/stove-1/tasks");
        assertEquals(200, tasks.statusCode());
        assertEquals(3, MAPPER.readTree(tasks.body()).size());
        assertEquals(404, post("/stove-1/tasks/missing/cancel", null).statusCode());
        assertEquals(405, get("/stove-1/tasks/" + taskId).statusCode());
        assertEquals(404, post("/stove-1/tracking/stop/extra", null).statusCode());
        assertEquals(405, get("/stove-1/tracking/stop").statusCode());
    }

    @Test
    void queuesTasksFifoAndAllowsOnlyTheQueueHeadToStart() throws Exception {
        post("/", """
                {
                  "id": "stove-1",
                  "name": "Kitchen stove",
                  "type": "stove",
                  "capabilities": ["START_AT_LEVEL"]
                }
                """);
        String firstId = MAPPER.readTree(post("/stove-1/tasks", """
                {"type": "START_AT_LEVEL", "level": 4, "durationMinutes": 30}
                """).body()).get("id").asText();
        String secondId = MAPPER.readTree(post("/stove-1/tasks", """
                {"type": "START_AT_LEVEL", "level": 2, "durationMinutes": 10}
                """).body()).get("id").asText();

        assertEquals(409, send("PATCH", "/stove-1/tasks/" + secondId, """
                {"status": "RUNNING"}
                """).statusCode());

        HttpResponse<String> firstRunning = send("PATCH", "/stove-1/tasks/" + firstId, """
                {"status": "RUNNING"}
                """);
        assertEquals(200, firstRunning.statusCode());
        JsonNode firstRunningBody = MAPPER.readTree(firstRunning.body());
        assertEquals(1, firstRunningBody.get("queuePosition").asInt());
        assertEquals(firstRunningBody.get("startedAt").asText(),
                firstRunningBody.get("scheduledStartAt").asText());

        JsonNode listed = MAPPER.readTree(get("/stove-1/tasks").body());
        assertEquals(firstId, listed.get(0).get("id").asText());
        assertEquals(1, listed.get(0).get("queuePosition").asInt());
        assertEquals(secondId, listed.get(1).get("id").asText());
        assertEquals(2, listed.get(1).get("queuePosition").asInt());
        assertEquals(listed.get(0).get("scheduledEndAt").asText(),
                listed.get(1).get("scheduledStartAt").asText());

        assertEquals(409, send("PATCH", "/stove-1/tasks/" + secondId, """
                {"status": "RUNNING"}
                """).statusCode());
        assertEquals(200, send("PATCH", "/stove-1/tasks/" + firstId, """
                {"status": "COMPLETED"}
                """).statusCode());
        HttpResponse<String> secondRunning = send("PATCH", "/stove-1/tasks/" + secondId, """
                {"status": "RUNNING"}
                """);
        assertEquals(200, secondRunning.statusCode());
        assertEquals("RUNNING", MAPPER.readTree(secondRunning.body()).get("status").asText());
    }

    @Test
    void persistsStateAcrossServerRestart() throws Exception {
        post("/", """
                {
                  "id": "fridge-1",
                  "name": "Kitchen fridge",
                  "type": "refrigerator",
                  "capabilities": ["USAGE_TRACKING", "START_AT_LEVEL"]
                }
                """);
        assertEquals(201, post("/fridge-1/tracking", null).statusCode());
        assertEquals(201, post("/fridge-1/telemetry", """
                {"timestamp": "%s", "temperature": 4.5}
                """.formatted(Instant.now().plusSeconds(1))).statusCode());
        String taskId = MAPPER.readTree(post("/fridge-1/tasks", """
                {"type": "START_AT_LEVEL", "level": 3, "durationMinutes": 30}
                """).body()).get("id").asText();

        server.stop();
        startServer(databasePath);

        JsonNode appliance = MAPPER.readTree(get("/fridge-1").body());
        assertEquals(4.5, appliance.get("latestReading").get("temperature").asDouble());
        JsonNode history = MAPPER.readTree(get("/fridge-1/telemetry").body());
        assertEquals(1, history.size());
        JsonNode tracking = MAPPER.readTree(get("/fridge-1/tracking").body());
        assertEquals(1, tracking.get("active").get("readingCount").asInt());
        assertEquals(4.5, tracking.get("active").get("currentTemperature").asDouble());
        JsonNode tasks = MAPPER.readTree(get("/fridge-1/tasks").body());
        assertEquals(1, tasks.size());
        assertEquals(taskId, tasks.get(0).get("id").asText());
        assertEquals("SCHEDULED", tasks.get(0).get("status").asText());
        assertEquals(1, tasks.get(0).get("queuePosition").asInt());

        String appendedId = MAPPER.readTree(post("/fridge-1/tasks", """
                {"type": "START_AT_LEVEL", "level": 2, "durationMinutes": 10}
                """).body()).get("id").asText();
        JsonNode afterAppend = MAPPER.readTree(get("/fridge-1/tasks").body());
        assertEquals(taskId, afterAppend.get(0).get("id").asText());
        assertEquals(appendedId, afterAppend.get(1).get("id").asText());
    }

    @Test
    void purgesExpiredDataOnOperationsUsingInjectedClock() throws Exception {
        MutableClock clock = new MutableClock(Instant.parse("2026-01-01T10:00:00Z"));
        try (CentralServer driven = new CentralServer(
                0, tempDir.resolve("retention.db"), clock)) {
            driven.start();
            serverUrl = "http://localhost:" + driven.getPort();
            baseUrl = serverUrl + "/api/appliances";

            post("/", """
                    {
                      "id": "stove-1",
                      "name": "Kitchen stove",
                      "type": "stove",
                      "capabilities": ["START_AT_LEVEL"]
                    }
                    """);
            assertEquals(201, post("/stove-1/telemetry", """
                    {"timestamp": "2026-01-01T10:00:00Z", "temperature": 180.0}
                    """).statusCode());
            String finishedId = MAPPER.readTree(post("/stove-1/tasks", """
                    {"type": "START_AT_LEVEL", "level": 4, "durationMinutes": 30}
                    """).body()).get("id").asText();
            send("PATCH", "/stove-1/tasks/" + finishedId, """
                    {"status": "RUNNING"}
                    """);
            send("PATCH", "/stove-1/tasks/" + finishedId, """
                    {"status": "COMPLETED"}
                    """);
            String activeId = MAPPER.readTree(post("/stove-1/tasks", """
                    {"type": "START_AT_LEVEL", "level": 3, "durationMinutes": 15}
                    """).body()).get("id").asText();

            clock.advanceSeconds(24 * 60 * 60 + 1);

            JsonNode appliance = MAPPER.readTree(get("/stove-1").body());
            assertFalse(appliance.has("latestReading"));
            assertEquals(0, MAPPER.readTree(get("/stove-1/telemetry").body()).size());
            JsonNode tasks = MAPPER.readTree(get("/stove-1/tasks").body());
            assertEquals(1, tasks.size());
            assertEquals(activeId, tasks.get(0).get("id").asText());
            assertEquals("SCHEDULED", tasks.get(0).get("status").asText());
        }
    }

    @Test
    void adminFlushPreservesActiveStateAndGuardsFullReset() throws Exception {
        post("/", """
                {
                  "id": "fridge-1",
                  "name": "Kitchen fridge",
                  "type": "refrigerator",
                  "capabilities": ["USAGE_TRACKING", "START_AT_LEVEL"]
                }
                """);
        assertEquals(201, post("/fridge-1/tracking", null).statusCode());
        assertEquals(201, post("/fridge-1/telemetry", """
                {"timestamp": "%s", "temperature": 4.5}
                """.formatted(Instant.now().plusSeconds(1))).statusCode());
        assertEquals(200, post("/fridge-1/tracking/stop", null).statusCode());
        assertEquals(201, post("/fridge-1/tracking", null).statusCode());
        assertEquals(201, post("/fridge-1/telemetry", """
                {"timestamp": "%s", "temperature": 5.5}
                """.formatted(Instant.now().plusSeconds(2))).statusCode());

        String finishedTaskId = MAPPER.readTree(post("/fridge-1/tasks", """
                {"type": "START_AT_LEVEL", "level": 3, "durationMinutes": 30}
                """).body()).get("id").asText();
        send("PATCH", "/fridge-1/tasks/" + finishedTaskId, """
                {"status": "RUNNING"}
                """);
        send("PATCH", "/fridge-1/tasks/" + finishedTaskId, """
                {"status": "COMPLETED"}
                """);
        String scheduledTaskId = MAPPER.readTree(post("/fridge-1/tasks", """
                {"type": "START_AT_LEVEL", "level": 2, "durationMinutes": 15}
                """).body()).get("id").asText();

        HttpResponse<String> flush = adminFlush(null);
        assertEquals(200, flush.statusCode());
        JsonNode flushBody = MAPPER.readTree(flush.body());
        assertFalse(flushBody.get("fullReset").asBoolean());
        assertEquals(0, flushBody.get("appliancesRemoved").asInt());
        assertEquals(1, flushBody.get("latestReadingsRemoved").asInt());
        assertEquals(2, flushBody.get("telemetryReadingsRemoved").asInt());
        assertEquals(1, flushBody.get("trackingSessionsRemoved").asInt());
        assertEquals(1, flushBody.get("tasksRemoved").asInt());

        JsonNode tracking = MAPPER.readTree(get("/fridge-1/tracking").body());
        assertEquals(1, tracking.get("active").get("readingCount").asInt());
        assertEquals(5.5, tracking.get("active").get("currentTemperature").asDouble());
        assertEquals(0, tracking.get("completed").size());
        JsonNode tasks = MAPPER.readTree(get("/fridge-1/tasks").body());
        assertEquals(1, tasks.size());
        assertEquals(scheduledTaskId, tasks.get(0).get("id").asText());
        assertEquals("SCHEDULED", tasks.get(0).get("status").asText());
        assertEquals(0, MAPPER.readTree(get("/fridge-1/telemetry").body()).size());
        assertFalse(MAPPER.readTree(get("/fridge-1").body()).has("latestReading"));
        assertEquals(1, MAPPER.readTree(get("/").body()).size());

        HttpResponse<String> conflict = adminFlush("""
                {"fullReset": true}
                """);
        assertEquals(409, conflict.statusCode());
        assertTrue(MAPPER.readTree(conflict.body()).has("error"));
        assertEquals(1, MAPPER.readTree(get("/").body()).size());
        assertTrue(MAPPER.readTree(get("/fridge-1/tracking").body()).get("active").isObject());

        assertEquals(200, post("/fridge-1/tracking/stop", null).statusCode());
        assertEquals(200, post("/fridge-1/tasks/" + scheduledTaskId + "/cancel", null).statusCode());
        HttpResponse<String> reset = adminFlush("""
                {"fullReset": true}
                """);
        assertEquals(200, reset.statusCode());
        JsonNode resetBody = MAPPER.readTree(reset.body());
        assertTrue(resetBody.get("fullReset").asBoolean());
        assertEquals(1, resetBody.get("appliancesRemoved").asInt());
        assertEquals(1, resetBody.get("trackingSessionsRemoved").asInt());
        assertEquals(1, resetBody.get("tasksRemoved").asInt());
        assertEquals(0, MAPPER.readTree(get("/").body()).size());
        assertEquals(404, get("/fridge-1").statusCode());
    }

    @Test
    void rejectsInvalidAdminRequests() throws Exception {
        HttpResponse<String> methodNotAllowed = sendTo(
                serverUrl + "/api/admin/flush", "GET", null);
        assertEquals(405, methodNotAllowed.statusCode());
        assertEquals("POST", methodNotAllowed.headers().firstValue("Allow").orElse(""));
        assertEquals(404, sendTo(serverUrl + "/api/admin/missing", "POST", "{}").statusCode());
        assertEquals(400, adminFlush("{").statusCode());
    }

    @Test
    void returnsConflictAndNotFoundErrors() throws Exception {
        post("/", """
                {"id": "fridge-1", "name": "Kitchen fridge", "type": "refrigerator"}
                """);

        HttpResponse<String> duplicate = post("/", """
                {"id": "fridge-1", "name": "Another fridge", "type": "refrigerator"}
                """);
        assertEquals(409, duplicate.statusCode());
        assertTrue(MAPPER.readTree(duplicate.body()).has("error"));

        assertEquals(404, get("/missing").statusCode());

        HttpResponse<String> telemetryUnknown = post("/missing/telemetry", """
                {"timestamp": "2026-01-01T10:15:30Z", "temperature": 4.5}
                """);
        assertEquals(404, telemetryUnknown.statusCode());

        assertEquals(404, get("/fridge-1/unknown").statusCode());
    }

    @Test
    void rejectsInvalidRequests() throws Exception {
        assertEquals(400, post("/", "{").statusCode());
        assertEquals(400, post("/", """
                {"id": "fridge-1", "name": "Kitchen fridge"}
                """).statusCode());

        post("/", """
                {"id": "fridge-1", "name": "Kitchen fridge", "type": "refrigerator"}
                """);

        assertEquals(400, post("/fridge-1/telemetry", """
                {"timestamp": "2026-01-01T10:15:30Z"}
                """).statusCode());
        assertEquals(400, post("/fridge-1/telemetry", """
                {"timestamp": "not-a-timestamp", "temperature": 4.5}
                """).statusCode());
        assertEquals(400, post("/fridge-1/telemetry", """
                {"timestamp": "2026-01-01T10:15:30Z", "temperature": 4.5, "operatingState": "MELTING"}
                """).statusCode());
    }

    @Test
    void rejectsUnsupportedMethods() throws Exception {
        post("/", """
                {"id": "fridge-1", "name": "Kitchen fridge", "type": "refrigerator"}
                """);

        HttpResponse<String> deleteCollection = send("DELETE", "/", null);
        assertEquals(405, deleteCollection.statusCode());
        assertEquals("GET, POST", deleteCollection.headers().firstValue("Allow").orElse(""));

        HttpResponse<String> putAppliance = send("PUT", "/fridge-1", """
                {"id": "fridge-1"}
                """);
        assertEquals(405, putAppliance.statusCode());
        assertEquals("GET", putAppliance.headers().firstValue("Allow").orElse(""));

        HttpResponse<String> deleteTelemetry = send("DELETE", "/fridge-1/telemetry", null);
        assertEquals(405, deleteTelemetry.statusCode());
        assertEquals("GET, POST", deleteTelemetry.headers().firstValue("Allow").orElse(""));
    }

    private void startServer(Path path) throws IOException {
        server = new CentralServer(0, path);
        server.start();
        client = HttpClient.newHttpClient();
        serverUrl = "http://localhost:" + server.getPort();
        baseUrl = serverUrl + "/api/appliances";
    }

    private HttpResponse<String> adminFlush(String body) throws Exception {
        return sendTo(serverUrl + "/api/admin/flush", "POST", body);
    }

    private HttpResponse<String> get(String path) throws Exception {
        return send("GET", path, null);
    }

    private HttpResponse<String> post(String path, String body) throws Exception {
        return send("POST", path, body);
    }

    private HttpResponse<String> send(String method, String path, String body) throws Exception {
        return sendTo(baseUrl + path, method, body);
    }

    private HttpResponse<String> sendTo(String url, String method, String body) throws Exception {
        HttpRequest.Builder builder = HttpRequest.newBuilder(URI.create(url));
        if (body == null) {
            builder.method(method, HttpRequest.BodyPublishers.noBody());
        } else {
            builder.header("Content-Type", "application/json")
                    .method(method, HttpRequest.BodyPublishers.ofString(body));
        }
        return client.send(builder.build(), HttpResponse.BodyHandlers.ofString());
    }

    private static String contentType(HttpResponse<String> response) {
        return response.headers().firstValue("Content-Type").orElse("");
    }
}
