package org.ull.esit.model;

import java.time.Instant;

/**
 * Immutable record of one usage-tracking session and its accumulated telemetry statistics.
 *
 * <p>A session is active while {@code endedAt} is {@code null}. Completed sessions keep
 * their final end instant and accumulated statistics so historical summaries remain stable
 * even after telemetry history is purged or flushed.</p>
 *
 * @param id                   unique session identifier
 * @param applianceId          identifier of the tracked appliance
 * @param startedAt            instant at which tracking started
 * @param endedAt              instant at which tracking stopped, or {@code null} while active
 * @param readingCount         number of telemetry readings collected during the session
 * @param temperatureCount     number of collected readings that carried a temperature
 * @param currentTemperature   most recent temperature, or {@code null} when none was seen
 * @param minimumTemperature   minimum temperature seen, or {@code null}
 * @param maximumTemperature   maximum temperature seen, or {@code null}
 * @param temperatureSum       sum of collected temperatures, used for the average
 */
public record UsageSession(
        String id,
        String applianceId,
        Instant startedAt,
        Instant endedAt,
        int readingCount,
        int temperatureCount,
        Double currentTemperature,
        Double minimumTemperature,
        Double maximumTemperature,
        double temperatureSum) {

    /**
     * Validates required fields, ensures an end instant is not before the start, and
     * rejects inconsistent accumulated statistics.
     */
    public UsageSession {
        Validation.requireText(id, "id");
        Validation.requireText(applianceId, "applianceId");
        if (startedAt == null) {
            throw new IllegalArgumentException("startedAt is required");
        }
        if (endedAt != null && endedAt.isBefore(startedAt)) {
            throw new IllegalArgumentException("endedAt must not be before startedAt");
        }
        if (readingCount < 0) {
            throw new IllegalArgumentException("readingCount must not be negative");
        }
        if (temperatureCount < 0 || temperatureCount > readingCount) {
            throw new IllegalArgumentException(
                    "temperatureCount must be between 0 and readingCount");
        }
        if (!Double.isFinite(temperatureSum)) {
            throw new IllegalArgumentException("temperatureSum must be finite");
        }
        if (temperatureCount == 0
                && (currentTemperature != null || minimumTemperature != null
                || maximumTemperature != null || temperatureSum != 0.0)) {
            throw new IllegalArgumentException(
                    "temperature statistics must be empty when no temperature was recorded");
        }
        if (temperatureCount > 0
                && (currentTemperature == null || minimumTemperature == null
                || maximumTemperature == null)) {
            throw new IllegalArgumentException(
                    "current, minimum and maximum temperatures are required");
        }
    }

    /**
     * Creates a new session with no collected readings.
     *
     * @param id          unique session identifier
     * @param applianceId identifier of the tracked appliance
     * @param startedAt   instant at which tracking started
     * @param endedAt     instant at which tracking stopped, or {@code null}
     */
    public UsageSession(String id, String applianceId, Instant startedAt, Instant endedAt) {
        this(id, applianceId, startedAt, endedAt, 0, 0, null, null, null, 0.0);
    }

    /**
     * Returns whether this session is still collecting readings.
     *
     * @return {@code true} when the session has not been stopped
     */
    public boolean active() {
        return endedAt == null;
    }

    /**
     * Returns a stopped copy of this session preserving its accumulated statistics.
     *
     * @param at the stop instant
     * @return a new completed session
     * @throws IllegalArgumentException if {@code at} is missing or before {@code startedAt}
     */
    public UsageSession stop(Instant at) {
        if (at == null) {
            throw new IllegalArgumentException("endedAt is required");
        }
        return new UsageSession(
                id, applianceId, startedAt, at,
                readingCount, temperatureCount,
                currentTemperature, minimumTemperature, maximumTemperature, temperatureSum);
    }

    /**
     * Returns a copy of this session with the supplied reading incorporated into its
     * counters and temperature statistics.
     *
     * @param reading the telemetry reading to record
     * @return a new session snapshot containing the reading's contribution
     * @throws IllegalArgumentException if {@code reading} is {@code null}
     */
    public UsageSession recordReading(SensorReading reading) {
        if (reading == null) {
            throw new IllegalArgumentException("reading is required");
        }
        int nextReadingCount = readingCount + 1;
        Double temperature = reading.temperature();
        if (temperature == null) {
            return new UsageSession(
                    id, applianceId, startedAt, endedAt,
                    nextReadingCount, temperatureCount,
                    currentTemperature, minimumTemperature, maximumTemperature, temperatureSum);
        }
        int nextTemperatureCount = temperatureCount + 1;
        double nextSum = temperatureSum + temperature;
        Double nextMinimum = minimumTemperature == null
                ? temperature
                : Math.min(minimumTemperature, temperature);
        Double nextMaximum = maximumTemperature == null
                ? temperature
                : Math.max(maximumTemperature, temperature);
        return new UsageSession(
                id, applianceId, startedAt, endedAt,
                nextReadingCount, nextTemperatureCount,
                temperature, nextMinimum, nextMaximum, nextSum);
    }
}
