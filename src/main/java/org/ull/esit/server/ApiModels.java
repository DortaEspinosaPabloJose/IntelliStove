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
     * @param capabilities   optional capability names; may be {@code null}
     */
    public record RegisterApplianceRequest(
            String id,
            String name,
            String type,
            String manufacturer,
            String model,
            String networkAddress,
            List<String> sensors,
            List<String> capabilities) {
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
     * @param capabilities   supported controller capability names, never {@code null}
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
            List<String> capabilities,
            ReadingResponse latestReading) {
    }

    /**
     * Request body for creating an automatic appliance task.
     *
     * @param type              required task type name, matched case-insensitively
     * @param durationMinutes   optional task duration in minutes
     * @param level             optional power level for level-based tasks
     * @param targetTemperature optional target temperature for temperature tasks
     * @param program           optional program name for program-based tasks
     * @param delayMinutes      optional initial delay for delayed-start tasks
     */
    public record CreateTaskRequest(
            String type,
            Integer durationMinutes,
            Integer level,
            Double targetTemperature,
            String program,
            Integer delayMinutes) {
    }

    /**
     * Request body for controller-reported task status transitions.
     *
     * @param status       required target status name
     * @param errorMessage optional failure reason when status is {@code FAILED}
     */
    public record TaskStatusRequest(
            String status,
            String errorMessage) {
    }

    /**
     * Task parameter representation returned in HTTP responses.
     *
     * @param durationMinutes   optional duration in minutes
     * @param level             optional power level
     * @param targetTemperature optional target temperature
     * @param program           optional program name
     * @param delayMinutes      optional initial delay in minutes
     */
    public record TaskParametersResponse(
            Integer durationMinutes,
            Integer level,
            Double targetTemperature,
            String program,
            Integer delayMinutes) {
    }

    /**
     * Task representation returned by task endpoints.
     *
     * @param id               unique task identifier
     * @param applianceId      target appliance identifier
     * @param type             task type name
     * @param parameters       validated task parameters
     * @param status           current lifecycle status
     * @param createdAt        creation timestamp
     * @param startedAt        start timestamp, or {@code null} while scheduled or cancelled
     * @param completedAt      terminal-state timestamp, or {@code null} while active
     * @param errorMessage     failure description, or {@code null}
     * @param queuePosition    1-based active queue position, or {@code null} when terminal
     * @param scheduledStartAt estimated or actual start timestamp, or {@code null}
     * @param scheduledEndAt   estimated completion timestamp, or {@code null}
     */
    public record TaskResponse(
            String id,
            String applianceId,
            String type,
            TaskParametersResponse parameters,
            String status,
            String createdAt,
            String startedAt,
            String completedAt,
            String errorMessage,
            Integer queuePosition,
            String scheduledStartAt,
            String scheduledEndAt) {
    }

    /**
     * Computed usage-tracking session representation returned in HTTP responses.
     *
     * @param id                 session identifier
     * @param applianceId        tracked appliance identifier
     * @param startedAt          session start timestamp
     * @param endedAt            session end timestamp, or {@code null} while active
     * @param active             whether the session is active
     * @param durationSeconds    elapsed or total duration in seconds
     * @param readingCount       number of readings received during the session
     * @param currentTemperature latest temperature, or {@code null}
     * @param minimumTemperature minimum temperature, or {@code null}
     * @param maximumTemperature maximum temperature, or {@code null}
     * @param averageTemperature average temperature, or {@code null}
     */
    public record UsageSessionResponse(
            String id,
            String applianceId,
            String startedAt,
            String endedAt,
            boolean active,
            long durationSeconds,
            int readingCount,
            Double currentTemperature,
            Double minimumTemperature,
            Double maximumTemperature,
            Double averageTemperature) {
    }

    /**
     * Tracking state representation returned by the tracking query endpoint.
     *
     * @param active    active session, or {@code null} when tracking is stopped
     * @param completed completed sessions, newest first
     */
    public record TrackingResponse(
            UsageSessionResponse active,
            List<UsageSessionResponse> completed) {
    }

    /**
     * Request body for the admin flush endpoint.
     *
     * @param fullReset optional flag requesting a full reset including appliance
     *                  registrations; defaults to {@code false} when omitted
     */
    public record FlushRequest(Boolean fullReset) {
    }

    /**
     * Response body describing the records removed by an admin flush.
     *
     * @param fullReset                whether appliance registrations were included
     * @param appliancesRemoved        registered appliances removed
     * @param latestReadingsRemoved    latest telemetry readings removed
     * @param telemetryReadingsRemoved telemetry history readings removed
     * @param trackingSessionsRemoved  completed tracking sessions removed
     * @param tasksRemoved             finished tasks removed
     */
    public record FlushResponse(
            boolean fullReset,
            int appliancesRemoved,
            int latestReadingsRemoved,
            int telemetryReadingsRemoved,
            int trackingSessionsRemoved,
            int tasksRemoved) {
    }

    /**
     * Error response body.
     *
     * @param error human-readable error message
     */
    public record ErrorResponse(String error) {
    }
}
