package org.ull.esit.appliances;

import com.fasterxml.jackson.databind.ObjectMapper;

import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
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
                "sensors", appliance.sensors()));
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

    private static String stripTrailingSlashes(String value) {
        String result = value;
        while (result.endsWith("/")) {
            result = result.substring(0, result.length() - 1);
        }
        return result;
    }
}
