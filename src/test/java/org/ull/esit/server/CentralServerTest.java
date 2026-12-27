package org.ull.esit.server;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Exercises the central server's HTTP/JSON API end to end against an ephemeral port.
 */
class CentralServerTest {

    private static final ObjectMapper MAPPER = new ObjectMapper();

    private CentralServer server;
    private HttpClient client;
    private String serverUrl;
    private String baseUrl;

    @BeforeEach
    void setUp() throws IOException {
        server = new CentralServer(0);
        server.start();
        client = HttpClient.newHttpClient();
        serverUrl = "http://localhost:" + server.getPort();
        baseUrl = serverUrl + "/api/appliances";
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

        HttpResponse<String> script = sendTo(serverUrl + "/app.js", "GET", null);
        assertEquals(200, script.statusCode());
        assertTrue(contentType(script).startsWith("application/javascript"));
        assertTrue(script.body().contains("/api/appliances"));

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
