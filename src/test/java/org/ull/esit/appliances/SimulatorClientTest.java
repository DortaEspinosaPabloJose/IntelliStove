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
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Verifies that the simulator client communicates with the central server HTTP API.
 */
class SimulatorClientTest {

    private static final ObjectMapper MAPPER = new ObjectMapper();

    @Test
    void registersApplianceAndPublishesTelemetry() throws Exception {
        try (CentralServer server = new CentralServer(0, Path.of(":memory:"))) {
            server.start();
            String baseUrl = "http://localhost:" + server.getPort();
            SimulatorClient client = new SimulatorClient(baseUrl + "/", MAPPER);
            SimulatedAppliance fridge = SimulatedAppliance.fridge();

            assertTrue(client.register(fridge));
            assertFalse(client.register(fridge));

            Instant timestamp = Instant.parse("2026-01-01T10:15:30Z");
            SimulatedReading reading = fridge.nextReading(timestamp);
            client.sendReading(reading);

            HttpResponse<String> response = HttpClient.newHttpClient().send(
                    HttpRequest.newBuilder(
                            URI.create(baseUrl + "/api/appliances/fridge-1/telemetry")).GET().build(),
                    HttpResponse.BodyHandlers.ofString());
            assertEquals(200, response.statusCode());
            JsonNode readings = MAPPER.readTree(response.body());
            assertEquals(1, readings.size());
            assertEquals("fridge-1", readings.get(0).get("applianceId").asText());
            assertEquals("2026-01-01T10:15:30Z", readings.get(0).get("timestamp").asText());
            assertEquals(reading.temperature(), readings.get(0).get("temperature").asDouble());
            assertEquals(reading.operatingState().name(), readings.get(0).get("operatingState").asText());
        }
    }

    @Test
    void rejectsMissingBaseUrl() {
        assertThrows(IllegalArgumentException.class, () -> new SimulatorClient(" ", MAPPER));
    }
}
