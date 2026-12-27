package org.ull.esit.model;

import java.time.Instant;

/**
 * Computed usage-tracking summary returned by the API.
 *
 * <p>Temperature values are {@code null} when no reading with a temperature was received
 * during the session. {@code currentTemperature} is the most recent reported
 * temperature, including completed sessions.</p>
 *
 * @param id                 unique session identifier
 * @param applianceId        identifier of the tracked appliance
 * @param startedAt          instant at which tracking started
 * @param endedAt            instant at which tracking stopped, or {@code null} while active
 * @param active             whether the session is still active
 * @param durationSeconds    elapsed session duration in seconds
 * @param readingCount       number of telemetry readings received during the session
 * @param currentTemperature latest temperature in the session, or {@code null}
 * @param minimumTemperature minimum temperature in the session, or {@code null}
 * @param maximumTemperature maximum temperature in the session, or {@code null}
 * @param averageTemperature average temperature in the session, or {@code null}
 */
public record UsageSessionSummary(
        String id,
        String applianceId,
        Instant startedAt,
        Instant endedAt,
        boolean active,
        long durationSeconds,
        int readingCount,
        Double currentTemperature,
        Double minimumTemperature,
        Double maximumTemperature,
        Double averageTemperature) {
}
