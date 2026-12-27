package org.ull.esit.server;

import java.util.List;

/**
 * JSON request and response records used by {@link ApplianceHttpHandler}.
 *
 * <p>Optional fields may be {@code null}; the server's configured object mapper omits
 * {@code null} properties from serialized JSON responses.</p>
 */
public final class ApiModels {

    private ApiModels() {
    }

    /**
     * Request body for registering an appliance.
     *
     * @param id             required unique appliance identifier
     * @param name           required appliance name
     * @param type           required appliance category
     * @param manufacturer   optional manufacturer
     * @param model          optional model
     * @param networkAddress optional network address
     * @param sensors        optional sensor names; may be {@code null}
     */
    public record RegisterApplianceRequest(
            String id,
            String name,
            String type,
            String manufacturer,
            String model,
            String networkAddress,
            List<String> sensors) {
    }

    /**
     * Request body for submitting telemetry for a registered appliance.
     *
     * @param timestamp      required ISO-8601 instant string
     * @param temperature    optional finite temperature value
     * @param powerUsage     optional finite power usage value
     * @param operatingState optional operating state name, matched case-insensitively
     */
    public record TelemetryRequest(
            String timestamp,
            Double temperature,
            Double powerUsage,
            String operatingState) {
    }

    /**
     * Telemetry reading representation returned in HTTP responses.
     *
     * @param applianceId    identifier of the appliance that produced the reading
     * @param timestamp      ISO-8601 instant string
     * @param temperature    optional temperature value
     * @param powerUsage     optional power usage value
     * @param operatingState optional operating state name
     */
    public record ReadingResponse(
            String applianceId,
            String timestamp,
            Double temperature,
            Double powerUsage,
            String operatingState) {
    }

    /**
     * Appliance representation returned by query and registration endpoints.
     *
     * @param id             unique appliance identifier
     * @param name           appliance name
     * @param type           appliance category
     * @param manufacturer   optional manufacturer
     * @param model          optional model
     * @param networkAddress optional network address
     * @param sensors        sensor names, never {@code null} in responses
     * @param latestReading  most recent telemetry reading, or {@code null} when none has
     *                       been received
     */
    public record ApplianceResponse(
            String id,
            String name,
            String type,
            String manufacturer,
            String model,
            String networkAddress,
            List<String> sensors,
            ReadingResponse latestReading) {
    }

    /**
     * Error response body.
     *
     * @param error human-readable error message
     */
    public record ErrorResponse(String error) {
    }
}
